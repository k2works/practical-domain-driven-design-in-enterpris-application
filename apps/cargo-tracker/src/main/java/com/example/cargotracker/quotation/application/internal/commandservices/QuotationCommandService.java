package com.example.cargotracker.quotation.application.internal.commandservices;

import com.example.cargotracker.quotation.application.internal.commands.CalculateQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.PresentQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.RequoteForAmendmentCommand;
import com.example.cargotracker.quotation.application.internal.commands.RequoteQuotationCommand;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestLookup;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestScope;
import com.example.cargotracker.quotation.domain.model.aggregates.ConcurrentQuotationUpdateException;
import com.example.cargotracker.quotation.domain.model.aggregates.DuplicateQuotationException;
import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.QuotationRepository;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.rules.RequotePolicy;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationViolations;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 見積りのコマンドを受け付ける入力ポート（US-03、社内の営業担当者が使う）。トランザクションの境界になる。
 * 1 つのトランザクションでは見積りの集約だけを更新し、輸送要求の状態は DE-03 を受けて別のトランザクションで変える（Bolt 10 の H1）。
 * 再見積りだけは、旧版と新しい見積りの 2 つの見積りを 1 つのトランザクションで書く（Q-INV-18 が見積りをまたぐ規則のため。
 * ドメインモデル「見積りの失効と置換」。Bolt 11）。営業担当者が扱えるのは担当企業の見積依頼だけで、どのコマンドも最初に担当範囲を
 * 判定する（{@link StaffTransportRequestScope}。範囲の外なら何も書かずに範囲外の結果を返す。Bolt 38f の決定 (10)）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code QuotationConfiguration} が担う。
 */
@Service
public class QuotationCommandService {

    private final QuotationRepository quotationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final StaffTransportRequestScope scope;
    private final BusinessOperationRecorder recorder;

    public QuotationCommandService(
            QuotationRepository quotationRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            StaffTransportRequestScope scope,
            BusinessOperationRecorder recorder) {
        this.quotationRepository = quotationRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.scope = scope;
        this.recorder = recorder;
    }

    /**
     * 見積りを作って算出する（作成中 → 承認待ち）。見積りを作れるのは、輸送要求が見積り作成中で、作成中・承認待ち・提示済みの
     * 見積りがないときだけ（Q-INV-18）。対象の版は輸送要求の現在の版。入力に違反があれば何も保存せずに違反を返す（AC3）。
     */
    @Transactional
    public CalculationOutcome calculate(CalculateQuotationCommand command, AuthenticatedActor operator) {
        TransportRequest request;
        switch (scope.find(command.number(), operator)) {
            case StaffTransportRequestLookup.Found(TransportRequest found) -> request = found;
            case StaffTransportRequestLookup.NotFound _ -> {
                return new CalculationOutcome.NotFound();
            }
            case StaffTransportRequestLookup.OutOfScope _ -> {
                return new CalculationOutcome.OutOfScope();
            }
        }
        if (request.status() != TransportRequestStatus.QUOTING) {
            return new CalculationOutcome.Rejected(QuotationRejection.TRANSPORT_REQUEST_NOT_QUOTING);
        }
        List<Quotation> existing = quotationRepository.findByTransportRequestId(request.id());
        if (existing.stream().anyMatch(Quotation::isActive)) {
            return new CalculationOutcome.Rejected(QuotationRejection.ALREADY_QUOTED);
        }
        int quotationNo = nextQuotationNo(existing);
        Quotation quotation = Quotation.create(
                new QuotationId(UUID.randomUUID()),
                request.id(),
                request.currentVersion().versionNo(),
                quotationNo);
        Optional<QuotationViolations> violations =
                quotation.calculate(command.input(), new UtcInstant(clock.instant()));
        if (violations.isPresent()) {
            return new CalculationOutcome.Invalid(violations.get());
        }
        try {
            quotationRepository.save(quotation);
        } catch (DuplicateQuotationException _) {
            // 同時の算出で、ほかの見積りが先に保存された（Q-INV-18。Bolt 9・10 レビュー R-02）
            return new CalculationOutcome.Rejected(QuotationRejection.ALREADY_QUOTED);
        }
        return new CalculationOutcome.Calculated(command.number(), quotationNo);
    }

    /** 見積りを社内承認して提示する（承認待ち → 提示済み）。提示時刻は Clock から得て、保存と同じトランザクションで DE-03 を発行する。 */
    @Transactional
    public PresentationOutcome present(PresentQuotationCommand command, AuthenticatedActor operator) {
        TransportRequest request;
        switch (scope.find(command.number(), operator)) {
            case StaffTransportRequestLookup.Found(TransportRequest inScope) -> request = inScope;
            case StaffTransportRequestLookup.NotFound _ -> {
                return new PresentationOutcome.NotFound();
            }
            case StaffTransportRequestLookup.OutOfScope _ -> {
                return new PresentationOutcome.OutOfScope();
            }
        }
        Optional<Quotation> found =
                quotationRepository.findByTransportRequestIdAndNo(request.id(), command.quotationNo());
        if (found.isEmpty()) {
            return new PresentationOutcome.NotFound();
        }
        Quotation quotation = found.get();
        // 荷主への通知の宛先（荷主企業と業務番号）を、DE-03 に載せるために渡す（Bolt 43-1）
        quotation.notifying(request.shipperCompanyId(), request.number().text());
        QuotationStatus before = quotation.status();
        UtcInstant presentedAt = new UtcInstant(clock.instant());
        Optional<QuotationRejection> rejection = quotation.presentInternally(command.approver(), presentedAt);
        if (rejection.isPresent()) {
            return new PresentationOutcome.Rejected(rejection.get());
        }
        try {
            quotationRepository.update(quotation);
        } catch (ConcurrentQuotationUpdateException _) {
            return new PresentationOutcome.Conflict();
        }
        quotation.domainEvents().forEach(eventPublisher::publishEvent);
        quotation.clearDomainEvents();
        recorder.record(new BusinessOperationEntry(
                BusinessOperation.QUOTATION_PRESENTED,
                operator,
                command.number().quotationReference(command.quotationNo()),
                command.quotationNo(),
                before.name(),
                quotation.status().name(),
                presentedAt));
        return new PresentationOutcome.Presented(command.number(), command.quotationNo());
    }

    /**
     * 見積りを再見積りする（US-03 AC5、Q-INV-07・18）。旧版を置換済み（有効期限を過ぎていれば失効）にし、次の見積り番号の
     * 新しい見積りを作って算出する（承認待ち）。見積依頼は見積り作成中・見積提示済み・経路設計中・荷主承認待ち・予約待ちのどれかで、
     * 旧版の対象の版が現在の版のときだけ。旧版が経路を持てば（荷主の承認の後に失効した見積りなど）、新しい見積りが経路・荷主の回答・
     * 経路方針を引き継ぐ（入力の経路方針は使わない。D-85。Bolt 35b）。
     * 旧版が置換済み・失効なら拒否し、入力に違反があれば何も保存せずに違反を返す。旧版の更新を先に書き、DB の部分一意インデックスに触れないようにする。
     */
    @Transactional
    public RequotationOutcome requote(RequoteQuotationCommand command, AuthenticatedActor operator) {
        TransportRequest request;
        switch (scope.find(command.number(), operator)) {
            case StaffTransportRequestLookup.Found(TransportRequest found) -> request = found;
            case StaffTransportRequestLookup.NotFound _ -> {
                return new RequotationOutcome.NotFound();
            }
            case StaffTransportRequestLookup.OutOfScope _ -> {
                return new RequotationOutcome.OutOfScope();
            }
        }
        List<Quotation> existing = quotationRepository.findByTransportRequestId(request.id());
        Optional<Quotation> previous = existing.stream()
                .filter(quotation -> quotation.quotationNo() == command.quotationNo())
                .findFirst();
        if (previous.isEmpty()) {
            return new RequotationOutcome.NotFound();
        }
        Quotation old = previous.get();
        UtcInstant now = new UtcInstant(clock.instant());
        // 輸送要求の状態・版と、置換済み・失効・期限内の承認済みの旧版は、入力を見る前に拒否する。判定は画面のボタン・GET と同じ照会を
        // 規則を使う（D-85。Bolt 35c）。旧版は、入力に誤りがないと分かってから置き換える
        Optional<QuotationRejection> rejection = RequotePolicy.rejection(request, old, now);
        if (rejection.isPresent()) {
            return new RequotationOutcome.Rejected(rejection.get());
        }
        int quotationNo = nextQuotationNo(existing);
        Quotation replacement = Quotation.create(
                new QuotationId(UUID.randomUUID()),
                request.id(),
                request.currentVersion().versionNo(),
                quotationNo);
        Optional<QuotationViolations> violations = replacement.calculate(command.input(), now);
        if (violations.isPresent()) {
            return new RequotationOutcome.Invalid(violations.get());
        }
        // 経路を持つ旧版（荷主の承認の後に失効した見積りなど）は、経路・荷主の回答・経路方針を新しい見積りへ引き継いで置き換わる
        // （D-85。Bolt 35b）。判定は上で通ったので拒まない
        old.requoteInto(replacement, now);
        try {
            quotationRepository.update(old);
        } catch (ConcurrentQuotationUpdateException _) {
            return new RequotationOutcome.Conflict();
        }
        // 旧版を更新できた（行を押さえた）後は、同じ旧版の再見積りは楽観ロックで止まるため、新しい見積りの保存が
        // 一意制約に触れるのは壊れた前提として例外のまま返し、旧版の更新ごとロールバックする
        quotationRepository.save(replacement);
        return new RequotationOutcome.Calculated(command.number(), quotationNo, old.status());
    }

    /**
     * 予約の変更（料金に影響する）の承認を受けて、予約確定済みの輸送要求の承認済みの見積りを再見積りし、そのまま社内承認して提示する
     * （US-05 AC4。Bolt 100-1。呼び手は予約の公開 API の入力ポートで、同じトランザクションで呼ぶ）。輸送要求が予約確定済みで、対象が
     * 荷主の承認済みの見積りで、割り当てた経路が再設計要でないときだけ受け付ける。旧版は置換済み（有効期限を過ぎていれば失効）にして、
     * 経路・荷主の回答・経路方針を新しい見積りに引き継ぐ（経路方針の入力は使わない）。提示すると荷主承認待ちに直行し、荷主の再承認を待つ。
     * 輸送要求の状態は動かさない（予約確定済みのまま。DE-03・DE-24 は先へだけ進める・戻す操作が予約確定済みに効かない）。入力に違反があれば
     * 何も保存せずに違反を返す。
     */
    @Transactional
    public RequotationOutcome requoteForAmendment(RequoteForAmendmentCommand command, AuthenticatedActor operator) {
        TransportRequest request;
        switch (scope.find(command.number(), operator)) {
            case StaffTransportRequestLookup.Found(TransportRequest found) -> request = found;
            case StaffTransportRequestLookup.NotFound _ -> {
                return new RequotationOutcome.NotFound();
            }
            case StaffTransportRequestLookup.OutOfScope _ -> {
                return new RequotationOutcome.OutOfScope();
            }
        }
        if (request.status() != TransportRequestStatus.BOOKED) {
            return new RequotationOutcome.Rejected(QuotationRejection.TRANSPORT_REQUEST_NOT_QUOTING);
        }
        List<Quotation> existing = quotationRepository.findByTransportRequestId(request.id());
        Optional<Quotation> previous = existing.stream()
                .filter(quotation -> quotation.id().equals(command.quotationId()))
                .findFirst();
        if (previous.isEmpty()) {
            return new RequotationOutcome.NotFound();
        }
        Quotation old = previous.get();
        UtcInstant now = new UtcInstant(clock.instant());
        int quotationNo = nextQuotationNo(existing);
        Quotation replacement = Quotation.create(
                new QuotationId(UUID.randomUUID()),
                request.id(),
                request.currentVersion().versionNo(),
                quotationNo);
        Optional<QuotationViolations> violations =
                replacement.calculate(withInheritedRoutePolicy(command.input(), old), now);
        if (violations.isPresent()) {
            return new RequotationOutcome.Invalid(violations.get());
        }
        AmendmentRequoteSource source = acceptRequoteSource(old, existing, replacement, now);
        if (source.rejection().isPresent()) {
            return new RequotationOutcome.Rejected(source.rejection().get());
        }
        replacement.notifying(request.shipperCompanyId(), request.number().text());
        String statusBeforePresenting = replacement.status().name();
        Optional<QuotationRejection> notPresented = replacement.presentInternally(operator.userId(), now);
        if (notPresented.isPresent()) {
            throw new IllegalStateException("再見積りの見積りを提示できません: " + notPresented.get());
        }
        if (!updateRequoteSources(old, source)) {
            return new RequotationOutcome.Conflict();
        }
        quotationRepository.save(replacement);
        replacement.domainEvents().forEach(eventPublisher::publishEvent);
        replacement.clearDomainEvents();
        recorder.record(new BusinessOperationEntry(
                BusinessOperation.QUOTATION_PRESENTED,
                operator,
                command.number().quotationReference(quotationNo),
                quotationNo,
                statusBeforePresenting,
                replacement.status().name(),
                now));
        return new RequotationOutcome.Calculated(command.number(), quotationNo, old.status());
    }

    /**
     * 再見積りの元になった見積りと、期限を過ぎて残った見積りを保存する。失効後のやり直しでは、元の見積りは変わらず（保存は何も変えない）、
     * 期限を過ぎて残った荷主承認待ちの見積りを無効にして有効な見積りを 1 つに保つ（Q-INV-18）。承認済みの元の見積りは置換済みで保存する。
     *
     * @return 競合なく保存できたとき true
     */
    private boolean updateRequoteSources(Quotation old, AmendmentRequoteSource source) {
        try {
            if (source.oldRetired()) {
                quotationRepository.update(old);
            }
            for (Quotation lapsed : source.lapsedActive()) {
                quotationRepository.update(lapsed);
            }
            return true;
        } catch (ConcurrentQuotationUpdateException _) {
            return false;
        }
    }

    /**
     * 予約の変更の取りやめで、再見積りで作った新しい見積りを無効にする（US-05 AC4。Bolt 101-1、呼び手は予約の公開 API の入力ポートで、
     * 同じトランザクションで呼ぶ）。予約が合意している見積り以外の、有効な見積り（荷主承認待ち・承認済み）だけを無効にする。無効にするものが
     * なければ 0 を返す（正当な結果）。
     *
     * <p>呼び手は予約の担当範囲と変更中であることを確かめた後でしか呼ばない。輸送要求が見つからない・担当の外・予約確定済みでないのは前提が
     * 崩れたデータの不整合か呼び出しの誤りなので、黙って 0 を返さず例外にする（呼び手のトランザクションごと巻き戻る。Bolt 108。F-8）。
     *
     * @return 無効にした見積りの数
     * @throws IllegalStateException 前提が崩れたとき
     */
    @Transactional
    public int voidRequotedForAmendmentCancellation(
            TransportRequestNumber number, QuotationId agreedQuotationId, AuthenticatedActor operator) {
        if (!(scope.find(number, operator) instanceof StaffTransportRequestLookup.Found(TransportRequest request))) {
            throw new IllegalStateException("予約の変更の取りやめの前提が崩れた（輸送要求が見つからないか担当の外）: " + number);
        }
        if (request.status() != TransportRequestStatus.BOOKED) {
            throw new IllegalStateException("予約の変更の取りやめの前提が崩れた（輸送要求が予約確定済みでない）: " + number + "、状態 " + request.status());
        }
        List<Quotation> requoted = quotationRepository.findByTransportRequestId(request.id()).stream()
                .filter(quotation -> !quotation.id().equals(agreedQuotationId))
                .filter(Quotation::voidByAmendmentCancellation)
                .toList();
        requoted.forEach(quotationRepository::update);
        return requoted.size();
    }

    /**
     * 予約の変更の再見積りの元の見積りを受け付ける。有効な状態の見積りは通常の道（承認済みだけ受ける）。置換済み・失効・無効の見積りは、
     * 再承認が来ないままやり直す道（US-05 AC4。Bolt 101-1）で、ほかに有効な見積りが残っていないときだけ受ける。期限を過ぎて残った荷主承認待ちの
     * 見積りは無効にし、期限内の見積りが残っていれば荷主の承認を待つ（受け付けない）。
     */
    private static AmendmentRequoteSource acceptRequoteSource(
            Quotation old, List<Quotation> existing, Quotation replacement, UtcInstant now) {
        if (old.status().countsAsActive()) {
            Optional<QuotationRejection> rejection = old.requoteForAmendmentInto(replacement, now);
            return new AmendmentRequoteSource(rejection, List.of(), rejection.isEmpty());
        }
        List<Quotation> active = existing.stream()
                .filter(quotation -> quotation.status().countsAsActive())
                .toList();
        if (active.stream().anyMatch(quotation -> !quotation.isExpiredAt(now))) {
            return new AmendmentRequoteSource(Optional.of(QuotationRejection.NOT_APPROVED), List.of(), false);
        }
        Optional<QuotationRejection> rejection = old.requoteForAmendmentAfterLapseInto(replacement);
        if (rejection.isPresent()) {
            return new AmendmentRequoteSource(rejection, List.of(), false);
        }
        active.forEach(Quotation::voidByAmendmentCancellation);
        return new AmendmentRequoteSource(Optional.empty(), active, false);
    }

    /** 再見積りの元の見積りの受付の結果（置換済みにした元の見積りと、無効にした有効な見積りは呼び手が保存する）。 */
    private record AmendmentRequoteSource(
            Optional<QuotationRejection> rejection, List<Quotation> lapsedActive, boolean oldRetired) {}

    /** 予約の変更の再見積りは経路方針を入力に持たないので、旧版の経路方針を入力に入れて検証を通す（引き継ぐ値の正は集約の操作）。 */
    private static QuotationInput withInheritedRoutePolicy(QuotationInput input, Quotation old) {
        return old.routePolicy()
                .map(policy -> new QuotationInput(
                        input.lines(),
                        input.currency(),
                        input.expiresAt(),
                        policy.via(),
                        policy.departureAt(),
                        policy.arrivalAt()))
                .orElse(input);
    }

    /** 次の見積り番号（輸送要求の見積りの番号の最大 + 1。同時の作成は UK と部分一意インデックスで止める。R-02・R-08）。 */
    private static int nextQuotationNo(List<Quotation> existing) {
        return existing.stream().mapToInt(Quotation::quotationNo).max().orElse(0) + 1;
    }
}

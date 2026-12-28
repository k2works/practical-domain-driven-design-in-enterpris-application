package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.queryservices.BookingConfirmationPage;
import com.example.cargotracker.booking.application.internal.queryservices.BookingDetail;
import com.example.cargotracker.booking.application.internal.queryservices.RecentBookings;
import com.example.cargotracker.booking.application.sagas.BookingSagaStatus;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecision;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentHandover;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentOutcome;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingCondition;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.platform.web.DateTimeDisplay;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;

/** S-09・S-24 の表示の値（社内の画面の日時は利用者のタイムゾーンと UTC を併記する。Bolt 22）。 */
final class BookingViews {

    private BookingViews() {}

    /** 見積りの表記（例: TR-2026-0001 見積 1）。 */
    static String subject(String transportRequestNumber, int quotationNo) {
        return transportRequestNumber + " " + quotation(quotationNo);
    }

    /** 見積りの表記（「見積 1」。S-10・S-24 の件名と C-06 の見積依頼の列で同じ）。 */
    static String quotation(int quotationNo) {
        return "見積 " + quotationNo;
    }

    static Optional<TrackingNumber> parseTrackingNumber(String text) {
        try {
            return Optional.of(new TrackingNumber(text));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    /**
     * S-09 の表示。
     *
     * @param transportRequestNumber 業務番号
     * @param quotationNo 見積り番号
     * @param subject 見積りの表記
     * @param expiresAt 有効期限
     * @param cargoSummary 貨物の要約（空なら null）
     * @param shipperApprovedAt 荷主の承認時刻
     * @param route 承認済み経路版（案件番号と経路版）
     * @param cargoMissing 必須貨物情報が欠けているか
     * @param cargoRejected 送ったときに必須貨物情報が欠けていて確定しなかったか
     * @param staffConfirmationMissing 送ったときに営業担当者の確認がなかったか
     * @param specialCargo 特殊貨物を含み確定できないか（開いたときから示し、確定の領域を出さない。US-04 AC5。Bolt 35）
     */
    record ConfirmationView(
            String transportRequestNumber,
            int quotationNo,
            String subject,
            String expiresAt,
            String cargoSummary,
            String shipperApprovedAt,
            String route,
            boolean cargoMissing,
            boolean cargoRejected,
            boolean staffConfirmationMissing,
            boolean specialCargo) {

        /** エラー要約を出すか（特殊貨物を含む、または送ったときに確定条件が欠けていた）。 */
        public boolean hasErrors() {
            return specialCargo || cargoRejected || staffConfirmationMissing;
        }
    }

    static ConfirmationView confirmation(
            String transportRequestNumber,
            int quotationNo,
            BookingConfirmationPage.Available page,
            List<BookingCondition> missing,
            boolean rejectedAsSpecialCargo) {
        BookingTerms terms = page.terms();
        boolean cargoMissing = terms.cargoSummary().isBlank();
        return new ConfirmationView(
                transportRequestNumber,
                quotationNo,
                subject(transportRequestNumber, quotationNo),
                staff(page.expiresAt()),
                cargoMissing ? null : terms.cargoSummary(),
                staff(page.shipperApprovedAt()),
                route(terms),
                cargoMissing,
                missing.contains(BookingCondition.REQUIRED_CARGO),
                missing.contains(BookingCondition.STAFF_CONFIRMATION),
                page.specialCargo() || rejectedAsSpecialCargo);
    }

    /**
     * S-24 の表示。
     *
     * @param trackingNumber 追跡番号
     * @param transportRequestNumber 業務番号
     * @param status 状態の表示名
     * @param versionNo 予約版の番号
     * @param committedAt 確定時刻（業務上の commit 時刻。ADR-016）
     * @param route 経路（案件番号と経路版）
     * @param cargoSummary 貨物の要約
     * @param trackingStart 追跡の開始（予約サガの状態）
     * @param trackingStartPending 追跡の開始が処理中か（完了の知らせ方を案内する）
     * @param amendments 変更・取消しの申請（申請番号の順）
     * @param amendingVersionNo 確定していない（変更中の）予約版の番号（なければ null）。ほかの版の項目は現在の合意の版
     * @param confirmation 変更中の予約を確定済みに戻す操作の表示（変更中でなければ null。Bolt 99-1）
     */
    record DetailView(
            String trackingNumber,
            String transportRequestNumber,
            String status,
            int versionNo,
            String committedAt,
            String route,
            String cargoSummary,
            String trackingStart,
            boolean trackingStartPending,
            List<AmendmentView> amendments,
            Integer amendingVersionNo,
            AmendmentConfirmationView confirmation) {}

    /**
     * 変更中の予約を確定済みに戻す操作の表示（US-05 AC4。Bolt 99-1）。
     *
     * @param outstanding まだ済んでいない対応（経路の再設計の確定、料金の再見積りと荷主の再承認）。空なら確定できる
     * @param expectedVersion 期待版（画面を開いたときの予約の版。B-INV-09）
     * @param requotable 料金に影響する変更の再見積りの入口を出すか（US-05 AC4。Bolt 100-2）
     * @param transportNotice 変更中に集荷・引渡しが登録されたときの警告（なければ null。US-05 AC4。Bolt 101-2、CP-5）
     */
    record AmendmentConfirmationView(
            List<String> outstanding, long expectedVersion, boolean requotable, String transportNotice) {

        public boolean confirmable() {
            return outstanding.isEmpty();
        }
    }

    static DetailView detail(BookingDetail detail) {
        Booking booking = detail.booking();
        BookingVersion version = booking.agreedVersion();
        return new DetailView(
                booking.trackingNumber().value(),
                booking.transportRequestNumber(),
                status(booking.status()),
                version.versionNo(),
                staff(version.committedAt()),
                route(version.terms()),
                version.terms().cargoSummary(),
                trackingStart(detail.sagaStatus()),
                trackingStartPending(detail.sagaStatus()),
                booking.amendmentRequests().stream()
                        .map(request -> staffAmendment(booking, request))
                        .toList(),
                amendingVersionNo(booking),
                confirmation(booking));
    }

    /** 変更中の予約が、まだ済んでいない対応と確定の入口を持つ表示。変更中でなければ null。 */
    private static AmendmentConfirmationView confirmation(Booking booking) {
        return booking.outstandingImpact()
                .map(impact -> new AmendmentConfirmationView(
                        outstanding(impact),
                        booking.aggregateVersion(),
                        booking.requoteRefusal().isEmpty(),
                        transportNotice(booking)))
                .orElse(null);
    }

    /** 変更中に届いた集荷・引渡しを、確定または取りやめを促す警告にする。段が集荷前なら null。 */
    private static String transportNotice(Booking booking) {
        return switch (booking.transportPhase()) {
            case BEFORE_PICKUP -> null;
            case AFTER_PICKUP -> "変更中に集荷が登録されました。変更を確定または取りやめてください";
            case COMPLETED -> "変更中に引渡しが登録されました。変更を確定または取りやめてください";
        };
    }

    private static List<String> outstanding(AmendmentImpact impact) {
        List<String> outstanding = new ArrayList<>();
        if (impact.routeAffected()) {
            outstanding.add("経路の再設計の確定");
        }
        if (impact.priceAffected()) {
            outstanding.add("料金の再見積りと荷主の再承認");
        }
        return List.copyOf(outstanding);
    }

    /**
     * 変更・取消しの申請の表示（US-05 AC3。Bolt 64）。
     *
     * @param requestNo 申請番号
     * @param kind 種類
     * @param status 状態の表示
     * @param requestedAt 申請の日時
     * @param detail 内容と理由
     * @param pending 承認待ちか（社内の画面が判断の入口を出す）
     * @param decisionNote 判断の理由（承認待ちなら null）
     * @param decidedAt 判断の日時（承認待ちなら null。判断した営業担当者は画面に出さない）
     * @param needs 承認した変更の申請で必要な対応（ほかは空）
     * @param caseNumber 引き継いだ有人案件の受付番号（引き継いでいなければ null）
     * @param handedOverAt 引き継ぎの日時（引き継いでいなければ null）
     */
    record AmendmentView(
            int requestNo,
            String kind,
            String status,
            String requestedAt,
            String detail,
            boolean pending,
            String decisionNote,
            String decidedAt,
            List<String> needs,
            String caseNumber,
            String handedOverAt) {}

    private static AmendmentView amendment(
            AmendmentRequest request,
            String pendingLabel,
            Function<UtcInstant, String> dateTime,
            Optional<AmendmentOutcome> outcome) {
        String kind =
                switch (request.kind()) {
                    case CHANGE -> "変更";
                    case CANCELLATION -> "取消し";
                };
        String status =
                switch (request.status()) {
                    case PENDING -> pendingLabel;
                    case APPROVED -> approvedLabel(outcome, dateTime);
                    case REJECTED -> "却下";
                    case ESCALATED -> "有人対応へ引き継ぎ";
                };
        return new AmendmentView(
                request.requestNo(),
                kind,
                status,
                dateTime.apply(request.requestedAt()),
                request.detail(),
                request.status() == AmendmentStatus.PENDING,
                request.decision().map(AmendmentDecision::note).orElse(null),
                request.decision()
                        .map(decision -> dateTime.apply(decision.decidedAt()))
                        .orElse(null),
                outcome.isPresent()
                        ? List.of()
                        : request.decision()
                                .flatMap(AmendmentDecision::impact)
                                .map(BookingViews::needs)
                                .orElse(List.of()),
                request.handover().map(AmendmentHandover::caseNumber).orElse(null),
                request.handover()
                        .map(handover -> dateTime.apply(handover.handedOverAt()))
                        .orElse(null));
    }

    /** 承認した申請の状況。変更の結果（確定・取りやめ）が出ていれば添える（D-201。Bolt 120）。 */
    private static String approvedLabel(Optional<AmendmentOutcome> outcome, Function<UtcInstant, String> dateTime) {
        return outcome.map(result -> switch (result) {
                    case AmendmentOutcome.Confirmed confirmed -> "承認（変更を確定。予約版 " + confirmed.versionNo() + "）";
                    case AmendmentOutcome.Cancelled cancelled -> "承認（変更を取りやめ。" + dateTime.apply(cancelled.at()) + "）";
                })
                .orElse("承認");
    }

    /** 変更の影響から必要になる対応（US-05 AC4。Bolt 65-1）。 */
    private static List<String> needs(AmendmentImpact impact) {
        List<String> needs = new ArrayList<>();
        if (impact.routeAffected()) {
            needs.add("経路の再設計が必要です");
        }
        if (impact.priceAffected()) {
            needs.add("再見積りと荷主の再承認が必要です");
        }
        return needs.isEmpty() ? List.of("料金と経路に影響はありません") : List.copyOf(needs);
    }

    /** 確定していない予約版の番号。なければ null。 */
    private static Integer amendingVersionNo(Booking booking) {
        return booking.currentVersion().agreed()
                ? null
                : booking.currentVersion().versionNo();
    }

    /** 社内の判断の画面の申請の表示（Bolt 65）。 */
    static AmendmentView staffAmendment(AmendmentRequest request) {
        return amendment(request, "承認待ち", BookingViews::staff, Optional.empty());
    }

    private static AmendmentView staffAmendment(Booking booking, AmendmentRequest request) {
        return amendment(request, "承認待ち", BookingViews::staff, booking.outcomeOf(request));
    }

    /**
     * C-07 予約の詳細（荷主）の表示。
     *
     * @param amendable いま変更・取消しを申請できるか
     * @param amendmentNotice 申請できない理由の案内（申請できれば null）。集荷の後は、依頼を引き継ぐことの案内
     * @param handover 集荷の後で、依頼を有人対応へ引き継ぐ入口を出すか（US-05 AC6）
     * @param approvalQuotationNo 変更中で、荷主がいま承認できる見積りの見積り番号（承認の画面へ導く。なければ null。D-203。Bolt 121-2）
     */
    record CustomerDetailView(
            String trackingNumber,
            String transportRequestNumber,
            String quotation,
            String status,
            boolean tracked,
            String tracking,
            int versionNo,
            String committedAt,
            String route,
            String cargoSummary,
            List<AmendmentView> amendments,
            boolean amendable,
            String amendmentNotice,
            Integer amendingVersionNo,
            boolean handover,
            Integer approvalQuotationNo) {}

    static CustomerDetailView customerDetail(Booking booking, BookingSagaStatus sagaStatus) {
        return customerDetail(booking, sagaStatus, OptionalInt.empty());
    }

    /**
     * C-07 の表示。変更中で荷主の承認が要る見積りがあれば、承認の画面（C-17）の見積り番号を添える（D-203。Bolt 121-2）。
     *
     * @param approvalQuotationNo 承認の画面へ導く見積り番号。なければ空
     */
    static CustomerDetailView customerDetail(
            Booking booking, BookingSagaStatus sagaStatus, OptionalInt approvalQuotationNo) {
        BookingVersion version = booking.agreedVersion();
        Optional<AmendmentRejection> refused = booking.checkRequestable();
        return new CustomerDetailView(
                booking.trackingNumber().value(),
                booking.transportRequestNumber(),
                quotation(booking.quotationNo()),
                status(booking.status()),
                tracked(sagaStatus),
                customerTracking(sagaStatus, booking.status() == BookingStatus.CANCELLED),
                version.versionNo(),
                DateTimeDisplay.customer(version.committedAt().instant()),
                route(version.terms()),
                version.terms().cargoSummary(),
                booking.amendmentRequests().stream()
                        .map(request -> amendment(
                                request,
                                "営業の承認待ち",
                                at -> DateTimeDisplay.customer(at.instant()),
                                booking.outcomeOf(request)))
                        .toList(),
                refused.isEmpty() && !booking.afterPickup(),
                booking.afterPickup()
                        ? HANDOVER_NOTICE
                        : refused.map(BookingViews::amendmentNotice).orElse(null),
                amendingVersionNo(booking),
                booking.afterPickup(),
                approvalQuotationNo.isPresent() ? approvalQuotationNo.getAsInt() : null);
    }

    private static final String HANDOVER_NOTICE = "集荷の後のため、通常の変更・取消しは受け付けられません。依頼は内容と理由を記録して、担当者の対応に引き継ぎます。";

    /** 画面を開いた後に予約が更新されていたときの案内（申請と判断で同じ。US-05 AC7。Bolt 67）。 */
    static final String STALE_NOTICE = "この予約はほかの操作で更新されています。最新の内容を確かめてから、もう一度送ってください。";

    /** 申請できない理由の荷主への案内。内容と理由の誤りは申請の画面で示すので、ここでは受けない。 */
    static String amendmentNotice(AmendmentRejection rejection) {
        return switch (rejection) {
            case STALE_VERSION -> STALE_NOTICE;
            case ALREADY_PENDING -> "承認待ちの申請があります。営業担当者の判断をお待ちください。";
            case CANCELLED -> "この予約は取り消されました。";
            case UNDER_AMENDMENT -> "この予約は変更中です。担当営業からの連絡をお待ちください。";
            case NOT_BEFORE_PICKUP -> "集荷の後は変更・取消しを申請できません。担当営業にご連絡ください。";
            case DETAIL_REQUIRED -> "内容と理由を入力してください";
            case DETAIL_TOO_LONG -> "内容と理由は 4,000 文字以内で入力してください";
        };
    }

    /**
     * 追跡の開始の表示。UI 設計の共通部品「処理中表示」の言葉（処理中・完了・有人確認要）で示し、処理中を完了と示さない（ADR-015）。
     * 失敗は「処理中」のまま示し、有人確認要で受付番号を示す（UI 設計。Bolt 25b の確認ポイント 6）。失敗・有人確認要は W8 で起きる。
     */
    static String trackingStart(BookingSagaStatus status) {
        return switch (status) {
            case IN_PROGRESS, FAILED -> "処理中";
            case COMPLETED -> "完了";
            case NEEDS_HUMAN -> "有人確認要（担当者が確認します）";
        };
    }

    /** 追跡の開始を「処理中」と示すか（失敗も処理中と示す）。S-24 は処理中のときだけ更新の案内を出す（Bolt 25b レビュー P-3）。 */
    static boolean trackingStartPending(BookingSagaStatus status) {
        return status == BookingSagaStatus.IN_PROGRESS || status == BookingSagaStatus.FAILED;
    }

    /**
     * S-10 予約一覧の 1 行の表示（Bolt 25b）。
     *
     * @param trackingNumber 追跡番号
     * @param quotation 見積りの表記（業務番号と見積り番号）
     * @param committedAt 確定時刻（最初の確定の時刻）
     * @param trackingStart 追跡の開始
     * @param bookingStatus 予約の状態（変更中を営業が見つけられるように示す。D-202。Bolt 119）
     * @param amendment 変更・取消しの申請の状況
     */
    record ListRow(
            String trackingNumber,
            String quotation,
            String committedAt,
            String trackingStart,
            String bookingStatus,
            String amendment) {}

    static List<ListRow> list(RecentBookings recent) {
        return recent.rows().stream()
                .map(row -> new ListRow(
                        row.trackingNumber().value(),
                        subject(row.transportRequestNumber(), row.quotationNo()),
                        staff(row.committedAt()),
                        trackingStart(row.sagaStatus()),
                        status(row.status()),
                        row.amendmentPending() ? "承認待ち" : "なし"))
                .toList();
    }

    // C-06 予約一覧（荷主。Bolt 27b）。日時は荷主の日時表示（UTC を併記しない）、予約サガの状態は荷主の語で示す

    /**
     * C-06 予約一覧の 1 行の表示。
     *
     * @param trackingNumber 追跡番号
     * @param tracked 追跡が始まっているか（追跡番号を C-10 の照会の結果へのリンクにする）
     * @param transportRequestNumber 業務番号（C-04 へのリンクにする）
     * @param quotation 見積りの表記（「見積 1」）
     * @param committedAt 確定時刻（最初の確定の時刻）
     * @param tracking 追跡の表示
     */
    record CustomerListRow(
            String trackingNumber,
            boolean tracked,
            String transportRequestNumber,
            String quotation,
            String committedAt,
            String tracking) {}

    static List<CustomerListRow> customerList(RecentBookings recent) {
        return recent.rows().stream()
                .map(row -> new CustomerListRow(
                        row.trackingNumber().value(),
                        tracked(row.sagaStatus()),
                        row.transportRequestNumber(),
                        quotation(row.quotationNo()),
                        DateTimeDisplay.customer(row.committedAt().instant()),
                        customerTracking(row.sagaStatus(), row.cancelled())))
                .toList();
    }

    /**
     * 荷主に示す追跡の表示（確認ポイント 4）。社内の「追跡の開始」（処理中・完了・有人確認要）を、貨物の側の状態として荷主の語で示す。
     * 失敗は共通部品「処理中表示」と同じく利用者には開始待ちと示し、有人確認要は人が確認することを示す。「準備中」は準備中の画面の語なので
     * 使わない。
     */
    static String customerTracking(BookingSagaStatus status, boolean cancelled) {
        if (cancelled) {
            return status(BookingStatus.CANCELLED);
        }
        return switch (status) {
            case IN_PROGRESS, FAILED -> "追跡の開始待ち";
            case COMPLETED -> "追跡中";
            case NEEDS_HUMAN -> "追跡の開始待ち（担当営業が確認します）";
        };
    }

    /** 追跡が始まっているか（荷主の一覧で追跡番号を C-10 の照会の結果へのリンクにする）。予約サガの完了だけ。 */
    static boolean tracked(BookingSagaStatus status) {
        return status == BookingSagaStatus.COMPLETED;
    }

    static String status(BookingStatus status) {
        return switch (status) {
            case CONFIRMED -> "確定済み";
            case AMENDING -> "変更中";
            case CANCELLED -> "取消済み";
            case IN_TRANSIT -> "輸送中";
            case COMPLETED -> "輸送完了";
        };
    }

    private static String route(BookingTerms terms) {
        return terms.routingCaseNumber() + " 版 " + terms.routeVersionNo();
    }

    private static String staff(UtcInstant instant) {
        return DateTimeDisplay.staff(instant.instant());
    }
}

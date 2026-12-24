package com.example.cargotracker.booking.infrastructure.config;

import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentPricingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.BookingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.BookingSagaCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.RouteReassignmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.TransportPhaseCommandService;
import com.example.cargotracker.booking.application.internal.eventhandlers.AmendmentQuotationReapprovalEventHandler;
import com.example.cargotracker.booking.application.internal.eventhandlers.BookingConfirmedEventHandler;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationAmendmentCancellations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationAmendmentRequotes;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationApprovalTargets;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationBookability;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationBookingNotifications;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingScheduleRestores;
import com.example.cargotracker.booking.application.internal.queryservices.AmendmentApprovalLinkQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.BookingAmendmentQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.BookingAmendmentRequestQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.BookingPartyQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.BookingQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.CustomerBookingQueryService;
import com.example.cargotracker.booking.application.sagas.BookingSagaRepository;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.aggregates.TrackingNumberIssuer;
import com.example.cargotracker.booking.infrastructure.persistence.RandomTrackingNumberIssuer;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalation;
import com.example.cargotracker.booking.interfaces.api.CargoMovementGate;
import com.example.cargotracker.booking.interfaces.api.TrackingScheduleRestoreGate;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequote;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteCancellation;
import com.example.cargotracker.quotation.interfaces.api.AwaitingApprovalQuotationQuery;
import com.example.cargotracker.quotation.interfaces.api.BookableQuotationQuery;
import com.example.cargotracker.quotation.interfaces.api.BookingNotification;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import java.security.SecureRandom;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 予約コンテキストの組み立て。アプリケーションサービスに送信アダプターと、見積りの公開 API をつなぐ（Bolt 23）。
 */
@Configuration(proxyBeanMethods = false)
public class BookingConfiguration {

    /** 見積りの公開 API（予約確定に使える見積りの照会）を予約の予約条件に変える腐敗防止層（ADR-016）。 */
    @Bean
    QuotationBookability quotationBookability(BookableQuotationQuery bookableQuotationQuery) {
        return new QuotationBookability(bookableQuotationQuery);
    }

    /** 追跡番号の発行。暗号論的に安全な乱数を使う（BR-07）。 */
    @Bean
    TrackingNumberIssuer trackingNumberIssuer(BookingRepository repository) {
        return new RandomTrackingNumberIssuer(repository, new SecureRandom());
    }

    /** 見積りの公開 API（予約確定済みの通知）を呼ぶ腐敗防止層（ADR-014）。 */
    @Bean
    QuotationBookingNotifications quotationBookingNotifications(BookingNotification bookingNotification) {
        return new QuotationBookingNotifications(bookingNotification);
    }

    /** DE-07 を受けて輸送要求を予約確定済みにする（Spring Modulith のイベントの記録を経て、別のトランザクションで動く）。 */
    @Bean
    BookingConfirmedEventHandler bookingConfirmedEventHandler(QuotationBookingNotifications notifications) {
        return new BookingConfirmedEventHandler(notifications);
    }

    @Bean
    BookingCommandService bookingCommandService(
            QuotationBookingNotifications quotationBookingNotifications,
            BookingRepository repository,
            BookingSagaRepository sagaRepository,
            TrackingNumberIssuer trackingNumberIssuer,
            QuotationBookability quotationBookability,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            BusinessOperationRecorder businessOperationRecorder) {
        return new BookingCommandService(
                repository,
                sagaRepository,
                trackingNumberIssuer,
                quotationBookability,
                quotationBookingNotifications,
                eventPublisher,
                clock,
                businessOperationRecorder);
    }

    /** 本予約の後の変更・取消しの申請の入力ポート（US-05 AC3。Bolt 64）。 */
    @Bean
    AmendmentCommandService amendmentCommandService(
            BookingRepository repository,
            BookingSagaRepository sagaRepository,
            TrackingCargoMovements trackingCargoMovements,
            TrackingAmendmentEscalations trackingAmendmentEscalations,
            Clock clock,
            BusinessOperationRecorder businessOperationRecorder,
            ApplicationEventPublisher eventPublisher) {
        return new AmendmentCommandService(
                repository,
                sagaRepository,
                trackingCargoMovements,
                trackingAmendmentEscalations,
                clock,
                businessOperationRecorder,
                eventPublisher);
    }

    /** 見積りの公開 API（予約の変更の再見積り）を呼ぶ腐敗防止層（US-05 AC4。Bolt 100-2）。 */
    @Bean
    QuotationAmendmentRequotes quotationAmendmentRequotes(AmendmentRequote amendmentRequote) {
        return new QuotationAmendmentRequotes(amendmentRequote);
    }

    /** 料金に影響する変更の再見積りと、荷主の再承認の割当ての入力ポート（US-05 AC4。Bolt 100-2）。 */
    @Bean
    AmendmentPricingCommandService amendmentPricingCommandService(
            BookingRepository repository, QuotationAmendmentRequotes quotationAmendmentRequotes) {
        return new AmendmentPricingCommandService(repository, quotationAmendmentRequotes);
    }

    /** 見積りの公開 API（予約の変更の取りやめ）を呼ぶ腐敗防止層（US-05 AC4。Bolt 101-1）。 */
    @Bean
    QuotationAmendmentCancellations quotationAmendmentCancellations(AmendmentRequoteCancellation cancellation) {
        return new QuotationAmendmentCancellations(cancellation);
    }

    /** 変更中の予約を変更前の合意のまま確定済みに戻す入力ポート（US-05 AC4 の取りやめ。Bolt 101-1）。 */
    @Bean
    AmendmentCancellationCommandService amendmentCancellationCommandService(
            BookingRepository repository,
            QuotationAmendmentCancellations quotationAmendmentCancellations,
            TrackingScheduleRestores trackingScheduleRestores,
            Clock clock,
            BusinessOperationRecorder businessOperationRecorder) {
        return new AmendmentCancellationCommandService(
                repository,
                quotationAmendmentCancellations,
                trackingScheduleRestores,
                clock,
                businessOperationRecorder);
    }

    /** 追跡が実装する予約の公開 API（取りやめた予約の経路版への予定の戻し）を呼ぶ腐敗防止層（Bolt 101-3）。 */
    @Bean
    TrackingScheduleRestores trackingScheduleRestores(TrackingScheduleRestoreGate trackingScheduleRestoreGate) {
        return new TrackingScheduleRestores(trackingScheduleRestoreGate);
    }

    /** DE-04 を受けて、変更中の予約に再承認された見積りを割り当てる（別のトランザクションで動く。Bolt 100-2）。 */
    @Bean
    AmendmentQuotationReapprovalEventHandler amendmentQuotationReapprovalEventHandler(
            AmendmentPricingCommandService amendmentPricingCommandService) {
        return new AmendmentQuotationReapprovalEventHandler(amendmentPricingCommandService);
    }

    /** 追跡が実装する予約の公開 API（集荷の後の申請の有人対応への引き継ぎ）を呼ぶ腐敗防止層（ADR-025。Bolt 66）。 */
    @Bean
    TrackingAmendmentEscalations trackingAmendmentEscalations(AmendmentEscalation amendmentEscalation) {
        return new TrackingAmendmentEscalations(amendmentEscalation);
    }

    /** 追跡が実装する予約の公開 API（貨物の動きの確かめと取消しの反映）を呼ぶ腐敗防止層（ADR-024。Bolt 65）。 */
    @Bean
    TrackingCargoMovements trackingCargoMovements(CargoMovementGate cargoMovementGate) {
        return new TrackingCargoMovements(cargoMovementGate);
    }

    /** 追跡の開始の結果で予約サガを完了にする入力ポート。予約の公開 API のインバウンドアダプターが委ねる（ADR-015。Bolt 25）。 */
    @Bean
    BookingSagaCommandService bookingSagaCommandService(BookingSagaRepository sagaRepository) {
        return new BookingSagaCommandService(sagaRepository);
    }

    /** 再設計で確定した新しい経路版を予約へ新しい予約版で割り当てる入力ポート。予約の公開 API のインバウンドアダプターが委ねる（Bolt 84-2）。 */
    @Bean
    RouteReassignmentCommandService routeReassignmentCommandService(BookingRepository repository) {
        return new RouteReassignmentCommandService(repository);
    }

    /** 集荷・引渡しの通知で予約の状態と輸送段階を進める入力ポート。予約の公開 API のインバウンドアダプターが委ねる（ADR-014。Bolt 39g2）。 */
    @Bean
    TransportPhaseCommandService transportPhaseCommandService(
            BookingRepository repository, TrackingAmendmentEscalations trackingAmendmentEscalations, Clock clock) {
        return new TransportPhaseCommandService(repository, trackingAmendmentEscalations, clock);
    }

    @Bean
    BookingQueryService bookingQueryService(
            BookingRepository repository,
            BookingSagaRepository sagaRepository,
            QuotationBookability quotationBookability,
            Clock clock) {
        return new BookingQueryService(repository, sagaRepository, quotationBookability, clock);
    }

    /** 予約の当事者の照会（荷受人の招待が使う公開 API の裏側。US-19。W14 の Bolt 90）。 */
    /** 予約の変更中かどうかの照会（D-199 の H-3b。Bolt 107-3）。 */
    @Bean
    BookingAmendmentQueryService bookingAmendmentQueryService(BookingRepository repository) {
        return new BookingAmendmentQueryService(repository);
    }

    @Bean
    BookingPartyQueryService bookingPartyQueryService(BookingRepository repository) {
        return new BookingPartyQueryService(repository);
    }

    /** 荷主の承認を待つ見積りの照会の腐敗防止層（D-203。Bolt 121-2）。 */
    @Bean
    QuotationApprovalTargets quotationApprovalTargets(AwaitingApprovalQuotationQuery awaitingApprovalQuotationQuery) {
        return new QuotationApprovalTargets(awaitingApprovalQuotationQuery);
    }

    /** 変更中の荷主の予約の詳細を、荷主の承認の画面へ導く照会（D-203。Bolt 121-2）。 */
    /** 経路設計の画面に出す、承認した変更の申請の照会（D-200。Bolt 122）。 */
    @Bean
    BookingAmendmentRequestQueryService bookingAmendmentRequestQueryService(BookingRepository repository) {
        return new BookingAmendmentRequestQueryService(repository);
    }

    @Bean
    AmendmentApprovalLinkQueryService amendmentApprovalLinkQueryService(QuotationApprovalTargets targets) {
        return new AmendmentApprovalLinkQueryService(targets);
    }

    /** 荷主の予約の照会（C-06。荷主企業で絞る。BR-07。Bolt 27b）。 */
    @Bean
    CustomerBookingQueryService customerBookingQueryService(
            BookingRepository repository, BookingSagaRepository sagaRepository) {
        return new CustomerBookingQueryService(repository, sagaRepository);
    }
}

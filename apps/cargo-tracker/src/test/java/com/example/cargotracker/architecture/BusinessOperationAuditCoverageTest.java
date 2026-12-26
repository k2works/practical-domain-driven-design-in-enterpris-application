package com.example.cargotracker.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * 業務の重要操作の監査記録の漏れの守り（US-17 AC1、ADR-028。Bolt 68-1-1 の CP-68-1-1-2）。見積り・経路・予約・追跡の書き込みのコマンドは、
 * 下の 2 つの閉じた一覧のどちらかに載せる。コマンドを足すと落ちるので、監査に残すかどうかをそのときに決める。
 */
class BusinessOperationAuditCoverageTest {

    /** 監査記録に残すコマンド。 */
    private static final Set<String> RECORDED = Set.of(
            "TransportRequestReviewService.approve",
            "TransportRequestReviewService.sendBack",
            "QuotationCommandService.present",
            "QuotationCommandService.requoteForAmendment",
            "TransportRequestCommandService.revise",
            "TransportRequestCommandService.resubmit",
            "TransportRequestCommandService.withdraw",
            "QuotationResponseService.approve",
            "QuotationResponseService.decline",
            "RoutingCaseCommandService.confirm",
            "BookingCommandService.confirm",
            "AmendmentCommandService.request",
            "AmendmentCommandService.decide",
            "AmendmentCommandService.confirmAmendment",
            "AmendmentCancellationCommandService.cancel",
            "TrackingRecordCommandService.registerMilestone",
            "TrackingRecordCommandService.adoptCandidate",
            "TrackingRecordCommandService.registerCorrection",
            "TrackingRecordCommandService.approveCorrection",
            "TrackingRecordCommandService.dismissCorrection");

    /** 記録しないコマンド（US-17 の対象の「承認・変更・訂正」でないもの）。 */
    private static final Set<String> NOT_RECORDED = Set.of(
            // 提出・算出・相談・経路設計の依頼
            "TransportRequestCommandService.submit",
            "QuotationCommandService.calculate",
            "QuotationCommandService.requote",
            "QuotationResponseService.requestRouteDesign",
            "QuotationResponseService.consult",
            "RoutingCaseCommandService.calculateCandidates",
            "RoutingCaseCommandService.startRedesign",
            "TrackingRecordCommandService.reviseDraft",
            // イベントや時刻を契機にシステムが行う反映
            "BookingNotificationService.notifyBooked",
            "QuotationExpiryNotificationService.detect",
            "RouteAssignmentService.assign",
            "RouteRedesignService.markRedesignRequired",
            "RouteReplacementService.reassign",
            "RoutingCaseCommandService.evaluateConfirmedRoute",
            "RoutingCaseCommandService.requestRedesignForAmendment",
            "BookingSagaCommandService.completeTrackingStart",
            "RouteReassignmentCommandService.reassign",
            // 再見積りの記録は見積り側（QUOTATION_PRESENTED）。再承認の割当ては DE-04 を契機にした反映
            "QuotationCommandService.voidRequotedForAmendmentCancellation",
            "AmendmentPricingCommandService.requote",
            "AmendmentPricingCommandService.assignReapprovedQuotation",
            "TransportPhaseCommandService.recordPickup",
            "TransportPhaseCommandService.recordDelivery",
            "TrackingCancellationService.cancelBeforePickup",
            "TrackingCancellationService.checkBeforePickup",
            // 変更の取りやめ（BOOKING_AMENDMENT_CANCELLED）に伴う追跡の予定の戻し。記録は予約側の取りやめが持つ
            "TrackingScheduleRestoreService.restore",
            // 有人対応（#54 に送った。AUD-01 の残り）
            "InquiryRecordingService.record",
            "ServiceCaseActionService.updateProgress",
            "ServiceCaseActionService.recordAnswer",
            "ServiceCaseActionService.close",
            "ServiceCaseActionService.reopen",
            "ServiceCaseActionService.reviseAnswerDue",
            "ServiceCaseCommandService.open",
            "ServiceCaseCommandService.receive",
            "SystemServiceCaseOpener.open",
            "WebInquiryRecorder.recordReopen",
            "WebInquiryRecorder.recordSelfLookup");

    private static final JavaClasses COMMAND_SERVICES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(
                    "com.example.cargotracker.quotation.application.internal.commandservices",
                    "com.example.cargotracker.routing.application.internal.commandservices",
                    "com.example.cargotracker.booking.application.internal.commandservices",
                    "com.example.cargotracker.tracking.application.internal.commandservices");

    @Test
    void 業務の書き込みのコマンドはどちらかの一覧に載っている() {
        Set<String> writeCommands = COMMAND_SERVICES.stream()
                .flatMap(javaClass -> javaClass.getMethods().stream())
                .filter(method -> method.getModifiers().contains(JavaModifier.PUBLIC))
                .filter(BusinessOperationAuditCoverageTest::writes)
                .map(method -> method.getOwner().getSimpleName() + "." + method.getName())
                .collect(Collectors.toSet());

        assertThat(writeCommands)
                .containsExactlyInAnyOrderElementsOf(
                        Stream.of(RECORDED, NOT_RECORDED).flatMap(Set::stream).toList());
    }

    @Test
    void 記録を呼ぶコマンドは記録するコマンドの一覧と一致する() {
        Set<String> callers = COMMAND_SERVICES.stream()
                .flatMap(javaClass -> javaClass.getMethods().stream())
                .filter(method -> method.getModifiers().contains(JavaModifier.PUBLIC))
                .filter(BusinessOperationAuditCoverageTest::callsRecorder)
                .map(method -> method.getOwner().getSimpleName() + "." + method.getName())
                .collect(Collectors.toSet());

        assertThat(callers).containsExactlyInAnyOrderElementsOf(RECORDED);
    }

    @Test
    void ラムダの中の記録の呼び出しも拾う() {
        JavaMethod method = new ClassFileImporter()
                .importClasses(LambdaCaller.class)
                .get(LambdaCaller.class)
                .getMethod("run");

        assertThat(callsRecorder(method)).isTrue();
    }

    /** ラムダの中だけで記録を呼ぶ部品（{@link #ラムダの中の記録の呼び出しも拾う} の確かめ用。Bolt 124）。 */
    static class LambdaCaller {

        private BusinessOperationRecorder recorder;

        public void run() {
            Runnable action = () -> recorder.record(null);
            action.run();
        }
    }

    /** メソッドが、同じクラスの中の呼び出しをたどって、監査の記録の部品を呼ぶか（Bolt 123-1。J-12）。 */
    private static boolean callsRecorder(JavaMethod method) {
        Set<JavaMethod> visited = new HashSet<>();
        ArrayDeque<JavaMethod> pending = new ArrayDeque<>(List.of(method));
        while (!pending.isEmpty()) {
            JavaMethod current = pending.pop();
            if (!visited.add(current)) {
                continue;
            }
            for (var call : current.getMethodCallsFromSelf()) {
                if (call.getTargetOwner().isEquivalentTo(BusinessOperationRecorder.class)) {
                    return true;
                }
                call.getTarget().resolveMember().ifPresent(target -> {
                    if (target instanceof JavaMethod targetMethod
                            && targetMethod.getOwner().equals(method.getOwner())) {
                        pending.push(targetMethod);
                    }
                });
            }
        }
        return false;
    }

    private static boolean writes(JavaMethod method) {
        return method.tryGetAnnotationOfType(Transactional.class)
                .map(transactional -> !transactional.readOnly())
                .orElse(false);
    }
}

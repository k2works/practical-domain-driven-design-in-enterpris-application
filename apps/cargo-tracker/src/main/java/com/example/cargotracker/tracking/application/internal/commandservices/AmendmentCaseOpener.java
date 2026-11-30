package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.tracking.application.internal.commands.OpenAmendmentCaseCommand;
import com.example.cargotracker.tracking.domain.model.valueobjects.CaseNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServiceCaseDraft;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServiceCaseKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServicePriority;
import org.springframework.stereotype.Service;

/**
 * 集荷の後の変更・取消しの申請を有人案件にする入力ポート（US-05 AC6、B-INV-07。ADR-025。Bolt 66）。種類は「変更・取消し」、優先度は高、
 * 担当部門は営業部（仮。台帳 D-174）。新しい予約版はないので、新版の参照には申請を書く。起票元キーは追跡番号と申請番号で、同じ申請からは
 * 2 件起票しない。認可は呼び手の予約が済ませる。起票できないときは例外を上げて、呼び手のトランザクションを戻す。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code TrackingConfiguration} が担う。
 */
@Service
public class AmendmentCaseOpener {

    private static final String DEPARTMENT = "営業部";
    private static final int MAX_CAUSE_LENGTH = 4000;
    private static final String TRUNCATED = "…（続きは予約の申請に残っています）";

    private final SystemServiceCaseOpener opener;

    public AmendmentCaseOpener(SystemServiceCaseOpener opener) {
        this.opener = opener;
    }

    public CaseNumber open(OpenAmendmentCaseCommand command) {
        ServiceCaseDraft draft = ServiceCaseDraft.of(
                        ServiceCaseKind.AMENDMENT, ServicePriority.HIGH, cause(command), DEPARTMENT)
                .withShipper(command.shipperCompanyId())
                .withBooking(command.bookingId())
                .withTracking(command.trackingNumber())
                .withVersions("予約版 " + command.bookingVersionNo(), "申請 " + command.requestNo() + "（新しい版なし）");
        String originRef = "AMENDMENT_REQUEST:" + command.trackingNumber().value() + ":" + command.requestNo();
        return switch (opener.open(draft, command.requestedBy(), originRef)) {
            case OpenServiceCaseOutcome.Opened opened -> numberOf(opened);
            case OpenServiceCaseOutcome.Duplicate(var existing) -> existing;
            case OpenServiceCaseOutcome.CalendarNotRegistered _ ->
                throw new IllegalStateException("営業カレンダーが未登録のため、集荷の後の申請の有人案件を起票できない");
            case OpenServiceCaseOutcome.Incomplete(var missing) ->
                throw new IllegalStateException("集荷の後の申請の有人案件の必須項目が足りない: " + missing);
            case OpenServiceCaseOutcome.NotPermitted _ -> throw new IllegalStateException("システムの起票が権限で拒まれた（起こり得ない）");
        };
    }

    private static CaseNumber numberOf(OpenServiceCaseOutcome.Opened opened) {
        return opened.number();
    }

    /** 案件の内容。見出しの後に申請の内容と理由を続け、上限を超える分は切る（全文は予約の申請にある）。 */
    private static String cause(OpenAmendmentCaseCommand command) {
        String heading = "集荷の後の" + (command.cancellation() ? "取消し" : "変更") + "の申請（追跡番号 "
                + command.trackingNumber().value() + "、申請 " + command.requestNo() + "）";
        String full = heading + "\n" + command.detail();
        if (full.codePointCount(0, full.length()) <= MAX_CAUSE_LENGTH) {
            return full;
        }
        return full.substring(0, full.offsetByCodePoints(0, MAX_CAUSE_LENGTH - TRUNCATED.length())) + TRUNCATED;
    }
}

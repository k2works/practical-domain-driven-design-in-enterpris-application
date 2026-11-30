package com.example.cargotracker.booking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.Objects;

/**
 * 変更・取消しの申請を承認または却下する（US-05 AC5。Bolt 65）。
 *
 * @param trackingNumber 追跡番号の表記
 * @param requestNo 申請番号
 * @param expectedVersion 期待版（判断の画面を開いたときの予約の版。B-INV-09）
 * @param approve 承認なら真、却下なら偽
 * @param priceAffected 変更の承認で、料金に影響するか（ほかの判断では使わない）
 * @param routeAffected 変更の承認で、経路に影響するか（ほかの判断では使わない）
 * @param note 判断の理由
 * @param operator 判断する営業担当者
 */
@Command
public record DecideAmendmentCommand(
        String trackingNumber,
        int requestNo,
        long expectedVersion,
        boolean approve,
        boolean priceAffected,
        boolean routeAffected,
        String note,
        AuthenticatedActor operator) {

    /** 影響を示さない判断（取消しの承認と却下）。 */
    public DecideAmendmentCommand(
            String trackingNumber,
            int requestNo,
            long expectedVersion,
            boolean approve,
            String note,
            AuthenticatedActor operator) {
        this(trackingNumber, requestNo, expectedVersion, approve, false, false, note, operator);
    }

    public DecideAmendmentCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(operator, "operator");
    }
}

package com.example.cargotracker.booking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.Objects;

/**
 * 変更・取消しの申請を承認または却下する（US-05 AC5。Bolt 65）。
 *
 * @param trackingNumber 追跡番号の表記
 * @param requestNo 申請番号
 * @param approve 承認なら真、却下なら偽
 * @param note 判断の理由
 * @param operator 判断する営業担当者
 */
@Command
public record DecideAmendmentCommand(
        String trackingNumber, int requestNo, boolean approve, String note, AuthenticatedActor operator) {

    public DecideAmendmentCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(operator, "operator");
    }
}

package com.example.cargotracker.booking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;

/**
 * 有人対応への引き継ぎ。集荷の後の申請を引き継いだ時刻と、起票した有人案件の受付番号（US-05 AC6、B-INV-07。Bolt 66）。
 *
 * @param handedOverAt 引き継いだ時刻
 * @param caseNumber 有人案件の受付番号の表記
 */
@ValueObject
public record AmendmentHandover(UtcInstant handedOverAt, String caseNumber) {

    public AmendmentHandover {
        Objects.requireNonNull(handedOverAt, "handedOverAt");
        Objects.requireNonNull(caseNumber, "caseNumber");
        if (caseNumber.isBlank()) {
            throw new IllegalArgumentException("受付番号が必要です");
        }
    }
}

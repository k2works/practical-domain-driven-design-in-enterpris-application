package com.example.cargotracker.booking.interfaces.api;

import java.util.Objects;

/**
 * 引き継ぎの受領（予約の公開 API。ADR-025。Bolt 66）。起票できないときは例外にする（呼び手のトランザクションを戻す）。
 *
 * @param caseNumber 有人案件の受付番号の表記
 */
public record AmendmentEscalationReceipt(String caseNumber) {

    public AmendmentEscalationReceipt {
        Objects.requireNonNull(caseNumber, "caseNumber");
    }
}

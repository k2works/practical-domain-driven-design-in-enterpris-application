package com.example.cargotracker.booking.domain.model.valueobjects;

import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;

/**
 * 承認した変更の結果（変更中の予約の確定か、取りやめか。D-201。Bolt 120）。予約版から導く値で、保存しない（取りやめの理由も保存しない。D-195）。
 */
public sealed interface AmendmentOutcome {

    /**
     * 変更を確定した。
     *
     * @param versionNo 確定した予約版の番号
     */
    record Confirmed(int versionNo) implements AmendmentOutcome {}

    /**
     * 変更を取りやめた。
     *
     * @param at 取りやめの時刻（取りやめを確定した版の commit 時刻）
     */
    record Cancelled(UtcInstant at) implements AmendmentOutcome {

        public Cancelled {
            Objects.requireNonNull(at, "at");
        }
    }
}

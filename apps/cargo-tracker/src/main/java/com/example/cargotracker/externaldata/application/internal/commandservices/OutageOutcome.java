package com.example.cargotracker.externaldata.application.internal.commandservices;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import java.util.Objects;
import java.util.UUID;

/**
 * 連携停止の記録と手動情報の登録の結果（{@link OutageService}。Bolt 77）。断るときは何も書かない。
 */
public sealed interface OutageOutcome {

    /**
     * 記録した（開始・復旧は停止期間 ID、手動情報の登録は手動情報 ID）。
     *
     * @param id 書いた行の ID
     */
    record Done(UUID id) implements OutageOutcome {

        public Done {
            Objects.requireNonNull(id, "id");
        }
    }

    /**
     * 断った（停止の定めによる）。
     *
     * @param reason 理由
     */
    record Refused(Refusal reason) implements OutageOutcome {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /**
     * 手動情報の入力を断った（入力の規則による）。
     *
     * @param reason 理由
     */
    record EntryRefused(ManualEntryRefusal reason) implements OutageOutcome {

        public EntryRefused {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** データ責任者でない。 */
    record NotPermitted() implements OutageOutcome {}

    /** 停止の定めによる断る理由。業務の見分けで、画面の文は持たない。 */
    enum Refusal {
        /** 情報源か停止がない。 */
        NOT_FOUND,
        /** 情報源が承認済みでも停止中でもない（候補）。 */
        SOURCE_NOT_ELIGIBLE,
        /** 同じ情報源の終わっていない停止がある。 */
        ALREADY_OPEN,
        /** 開始の時刻が未来。 */
        START_IN_FUTURE,
        /** 復旧の時刻が開始以前。 */
        END_NOT_AFTER_START,
        /** 復旧の時刻が未来。 */
        END_IN_FUTURE,
        /** 停止はもう終わっている（復旧の記録）。 */
        ALREADY_ENDED,
        /** 停止が終わっているので手動情報を登録できない。 */
        OUTAGE_ENDED
    }
}

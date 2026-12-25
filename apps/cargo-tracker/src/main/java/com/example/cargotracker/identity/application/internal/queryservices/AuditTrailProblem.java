package com.example.cargotracker.identity.application.internal.queryservices;

/** 監査証跡の照会の条件を受け付けない理由（US-17。Bolt 68）。 */
public enum AuditTrailProblem {
    /** 終了日が開始日より前。 */
    PERIOD_REVERSED,
    /** 期間が上限（31 日。対象の種類と ID を指定したときは 366 日）を超える。 */
    PERIOD_TOO_LONG,
    /** 対象の ID だけを指定した。 */
    TARGET_TYPE_REQUIRED,
    /** ページが 1 未満か、読めない。 */
    PAGE_OUT_OF_RANGE
}

package com.example.cargotracker.tracking.domain.model.aggregates;

/** 追跡記録への予約の取消しの反映の結果（ADR-024。Bolt 65）。 */
public sealed interface TrackingCancellation {

    /**
     * 予約状態を取消済みにした。
     *
     * @param trackingRecord 予約状態を変えた追跡記録（集約の版は変えない。保存のときに増やす）
     */
    record Cancelled(TrackingRecord trackingRecord) implements TrackingCancellation {}

    record AlreadyCancelled() implements TrackingCancellation {}

    /** 採用済みか確認中の実績がある（下書きと保持のみは数えない）。 */
    record CargoMoved() implements TrackingCancellation {}
}

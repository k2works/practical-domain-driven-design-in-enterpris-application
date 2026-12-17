package com.example.cargotracker.booking.interfaces.api;

/**
 * 貨物がもう動いたかの確かめと、予約の取消しの反映（予約の公開 API。ADR-024。Bolt 65）。<strong>追跡が実装し、予約が呼ぶ</strong>。
 * 依存の向き（追跡 → 予約）を変えずに、承認の時点で追跡に同期で確かめる（B-INV-06）。呼び手のトランザクションの中でだけ呼ぶ。
 */
public interface CargoMovementGate {

    /**
     * 採用済みか確認中の実績がなければ、追跡の予約状態を取消済みにする。追跡の記録の行を押さえるので、呼び手のトランザクションが終わるまで
     * 実績の登録は待つ。
     *
     * @param request 取り消す予約
     * @return 結果。業務の理由で取り消せないときも例外にしない
     */
    CargoCancellationReceipt cancelBeforePickup(CargoCancellationRequest request);

    /**
     * 採用済みか確認中の実績がないかを確かめる。追跡は変えない（変更の承認。Bolt 65-1）。追跡の記録の行を押さえるので、呼び手のトランザクションが
     * 終わるまで実績の採用は待つ。
     *
     * @param request 確かめる予約
     * @return 結果
     */
    CargoMovementReceipt checkBeforePickup(CargoCancellationRequest request);
}

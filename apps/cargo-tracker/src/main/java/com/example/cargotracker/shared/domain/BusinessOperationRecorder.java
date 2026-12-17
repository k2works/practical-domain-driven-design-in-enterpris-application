package com.example.cargotracker.shared.domain;

/**
 * 業務の重要操作の記録のポート（US-17 AC1、ADR-028）。業務の各コンテキストのコマンドサービスが、操作の保存に成功した後に呼び、
 * アクセス・監査（identity）が監査記録に同期で書く。共有カーネルに置く振る舞いのある型は、このポート、{@link OutOfScopeAttemptRecorder}、
 * {@link BusinessOperationEvidenceSource} の 3 つだけ。
 *
 * <p>約束:
 *
 * <ul>
 *   <li>業務の操作のトランザクションの中で呼ぶ。トランザクションがなければ例外にする
 *   <li>書けなければ例外にし、業務の変更も戻す
 *   <li>拒否・競合・担当範囲の外・対象なしでは呼ばない
 * </ul>
 */
public interface BusinessOperationRecorder {

    void record(BusinessOperationEntry entry);
}

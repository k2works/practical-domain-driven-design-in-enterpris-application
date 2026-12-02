package com.example.cargotracker.externaldata.domain.model.aggregates;

import java.util.UUID;

/**
 * 同じ情報源の続いている停止がもうある（同時の記録・二重の送信で先に書かれた。部分一意索引）。リポジトリが DB の例外（Spring の
 * {@code DuplicateKeyException}）を名指ししないための名前付きの例外（Bolt 77。前例 {@link DuplicateReceivedRecordDecisionException}）。
 */
public final class DuplicateOpenOutageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private DuplicateOpenOutageException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * 続いている停止の重複。
     *
     * @param dataSourceId 情報源 ID
     * @param cause 元の例外（メモリの実装は null）
     * @return 例外
     */
    public static DuplicateOpenOutageException of(UUID dataSourceId, Throwable cause) {
        return new DuplicateOpenOutageException("続いている停止がもうある: " + dataSourceId, cause);
    }
}

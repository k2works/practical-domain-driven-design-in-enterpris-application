package com.example.cargotracker.identity.domain.model.aggregates;

import com.example.cargotracker.shared.domain.UserId;
import java.io.Serial;
import java.util.Objects;

/**
 * 読めない利用者の行。保存した利用者の行が利用者の不変条件に合わない（役割が 0 件、知らない役割・状態の名前、形の誤ったメールアドレスなど。
 * データの不整合）。利用者の入力の誤りではないので、利用者の読み出し（{@link UserRepository}・{@link UserStandingRepository}）の実装が、
 * 行を利用者にできないときだけこの例外に包んで投げる。DB に届かないなどの読み出しの誤りは包まない（ほかの例外のまま 500 にして
 * ログに残す）。session の確かめと登録の判定はこの例外だけを捕まえ、拒否へ倒す（fail-closed。#53）。
 * 引数の誤りでなく保存したデータの状態なので {@link RuntimeException} を継ぐ（{@link UnreadableCredentialException} と同じ）。
 */
public final class UnreadableUserRecordException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient UserId userId;

    public UnreadableUserRecordException(UserId userId, Throwable cause) {
        super("利用者 " + Objects.requireNonNull(userId, "userId").value() + " の行を利用者にできない: " + cause.getMessage(), cause);
        this.userId = userId;
    }

    /** 読めなかった行の利用者 ID。 */
    public UserId userId() {
        return userId;
    }
}

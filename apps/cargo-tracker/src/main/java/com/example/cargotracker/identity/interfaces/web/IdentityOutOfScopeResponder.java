package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * アクセス・監査の画面の担当範囲の外への試行に応える部品（W14 の Bolt 90。US-19 AC3、SEC-12、ADR-019）。他社の予約への荷受人の招待の試行を
 * 予約（ID は追跡番号）としてアクセス・監査の記録に残し、404 を返す（他社の予約があることを知らせない。BR-07）。記録のポートを呼ぶのは
 * アクセス・監査の画面の側ではこの部品だけで、トランザクションの外で呼ぶ（ポートは外側のトランザクションの中では拒む。ArchUnit の規則が守る）。
 * この部品を規則の閉じた一覧に足したのは、人の決定（2026-12-06、Bolt 90 の結果の承認の前の確認）。
 */
@Component
public class IdentityOutOfScopeResponder {

    private final OutOfScopeAttemptRecorder recorder;

    public IdentityOutOfScopeResponder(OutOfScopeAttemptRecorder recorder) {
        this.recorder = recorder;
    }

    /**
     * 他社の参照許可を開く・受諾する荷受人の試行を記録し、返す 404 を作る（許可の ID を記録する。W14 の Bolt 91）。
     *
     * @param actor 試行した操作者
     * @param grantId 参照許可の ID
     */
    public ResponseStatusException recordGrantAndNotFound(AuthenticatedActor actor, java.util.UUID grantId) {
        recorder.recordOutOfScope(actor, ScopedResourceKind.ACCESS_GRANT, grantId.toString());
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    /**
     * 他社の予約に荷受人を招待する荷主担当者の試行を記録し、返す 404 を作る。
     *
     * @param actor 試行した操作者
     * @param trackingNumber 追跡番号
     */
    public ResponseStatusException recordBookingAndNotFound(AuthenticatedActor actor, String trackingNumber) {
        recorder.recordOutOfScope(actor, ScopedResourceKind.BOOKING, trackingNumber);
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}

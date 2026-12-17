package com.example.cargotracker.quotation.interfaces.api;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.UUID;

/**
 * 予約の変更の取りやめで、再見積りで作った新しい見積りを無効にする（見積りの公開 API の操作。US-05 AC4。Bolt 101-1）。予約が、営業担当者の
 * 取りやめを受けて同じトランザクションで呼ぶ。予約が合意している見積り以外の、有効な見積り（荷主承認待ち・承認済み）だけを無効にする
 * （予約が合意している承認済みの見積りは、再見積りの前なら有効なので変えない）。輸送要求の状態は動かさない。
 */
public interface AmendmentRequoteCancellation {

    /**
     * 予約が合意している見積り以外の有効な見積りを無効にする。
     *
     * @param transportRequestNumber 業務番号の表記
     * @param agreedQuotationId 予約が合意している見積りの ID（無効にしない）
     * @param operator 操作者（営業担当者。担当企業の判定に使う）
     * @return 無効にした見積りの数（再見積りがなければ、担当の外・見つからないときも 0）
     */
    int voidRequoted(String transportRequestNumber, UUID agreedQuotationId, AuthenticatedActor operator);
}

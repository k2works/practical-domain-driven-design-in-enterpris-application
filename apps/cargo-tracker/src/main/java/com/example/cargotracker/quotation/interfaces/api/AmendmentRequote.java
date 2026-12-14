package com.example.cargotracker.quotation.interfaces.api;

/**
 * 予約の変更（料金に影響する）の再見積り（見積りの公開 API の操作。US-05 AC4。Bolt 100-1）。予約が、営業担当者が料金に影響する変更を
 * 承認して変更中になった予約について、営業担当者の入力を受けて同じトランザクションで呼ぶ。予約確定済みの輸送要求の、荷主の承認済みの
 * 見積りを置換済みにして新しい見積りを作り、経路・荷主の回答・経路方針を引き継いで社内承認・提示する（荷主の再承認を待つ）。輸送要求の
 * 状態は動かさない。業務の理由で受け付けないときは例外にせず結果で返す。
 */
public interface AmendmentRequote {

    /**
     * 予約が合意している見積りを再見積りして提示する。
     *
     * @param request 業務番号・置き換える見積り番号・料金明細・通貨・有効期限・操作者
     * @return 再見積りの結果
     */
    AmendmentRequoteResult requote(AmendmentRequoteRequest request);
}

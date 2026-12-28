package com.example.cargotracker.quotation.interfaces.api;

import java.util.Optional;
import java.util.UUID;

/**
 * 荷主の承認を待つ見積りの照会（見積りの公開 API。D-203。Bolt 121-2）。<strong>見積りが実装し、予約が呼ぶ</strong>。予約の詳細（C-07）が、
 * 変更中の荷主を承認の画面（C-17）へ導くために使う。読むだけで、料金・経路などの中身は渡さない。
 */
public interface AwaitingApprovalQuotationQuery {

    /**
     * 輸送要求の、いま荷主が承認できる見積りを引く。荷主企業で絞り、他社の輸送要求は見つからない。
     *
     * @param transportRequestNumber 業務番号の表記
     * @param shipperCompanyId 荷主企業
     * @return 承認できる見積りのうち見積り番号が最大のもの。なければ空
     */
    Optional<AwaitingApprovalQuotation> find(String transportRequestNumber, UUID shipperCompanyId);
}

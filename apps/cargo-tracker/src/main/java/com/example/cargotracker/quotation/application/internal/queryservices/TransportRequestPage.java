package com.example.cargotracker.quotation.application.internal.queryservices;

import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestSummary;
import java.util.List;

/**
 * 荷主の見積依頼の一覧（C-02）の 1 ページ分（#57）。1 ページは {@link TransportRequestQueryService#PAGE_SIZE} 件で、示す頁は 1 から
 * {@code pageCount} まで（件数が 0 でも頁の数は 1）。
 *
 * @param items この頁の依頼（最初の提出時刻の新しい順）
 * @param page 示す頁（1 始まり。範囲外の指定は照会が端の頁に丸めた後の値）
 * @param pageCount 頁の数（1 以上）
 * @param total 荷主企業の依頼の総件数
 */
public record TransportRequestPage(List<TransportRequestSummary> items, int page, int pageCount, int total) {

    public TransportRequestPage {
        items = List.copyOf(items);
    }

    public boolean hasPrevious() {
        return page > 1;
    }

    public boolean hasNext() {
        return page < pageCount;
    }

    /** この頁の最初の件の通し番号（1 始まり。件がなければ 0）。 */
    public int firstNumber() {
        return items.isEmpty() ? 0 : (page - 1) * TransportRequestQueryService.PAGE_SIZE + 1;
    }

    /** この頁の最後の件の通し番号（件がなければ 0）。 */
    public int lastNumber() {
        return items.isEmpty() ? 0 : firstNumber() + items.size() - 1;
    }
}

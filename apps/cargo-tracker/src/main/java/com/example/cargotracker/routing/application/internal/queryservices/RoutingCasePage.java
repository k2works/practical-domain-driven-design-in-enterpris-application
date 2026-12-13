package com.example.cargotracker.routing.application.internal.queryservices;

import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import java.util.List;

/**
 * 経路設計案件の一覧（S-05）の 1 ページ分（#57）。1 ページは {@link RoutingCaseQueryService#PAGE_SIZE} 件で、示す頁は 1 から
 * {@code pageCount} まで（件数が 0 でも頁の数は 1）。
 *
 * @param items この頁の案件（見積有効期限の近い順）
 * @param page 示す頁（1 始まり。範囲外の指定は照会が端の頁に丸めた後の値）
 * @param pageCount 頁の数（1 以上）
 * @param total 担当企業の案件の総件数
 */
public record RoutingCasePage(List<RoutingCaseSummary> items, int page, int pageCount, int total) {

    public RoutingCasePage {
        items = List.copyOf(items);
    }

    /** 担当企業がないときなどの、案件のない 1 頁。 */
    public static RoutingCasePage empty() {
        return new RoutingCasePage(List.of(), 1, 1, 0);
    }

    public boolean hasPrevious() {
        return page > 1;
    }

    public boolean hasNext() {
        return page < pageCount;
    }

    /** この頁の最初の件の通し番号（1 始まり。件がなければ 0）。 */
    public int firstNumber() {
        return items.isEmpty() ? 0 : (page - 1) * RoutingCaseQueryService.PAGE_SIZE + 1;
    }

    /** この頁の最後の件の通し番号（件がなければ 0）。 */
    public int lastNumber() {
        return items.isEmpty() ? 0 : firstNumber() + items.size() - 1;
    }
}

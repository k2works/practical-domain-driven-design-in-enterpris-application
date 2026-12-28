package com.example.cargotracker.quotation.interfaces.api;

/**
 * 荷主の承認を待つ見積り（見積りの公開 API の照会の結果。D-203。Bolt 121-2）。
 *
 * @param quotationNo 見積り番号
 */
public record AwaitingApprovalQuotation(int quotationNo) {}

package com.example.cargotracker.tracking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Objects;
import java.util.UUID;

/**
 * 集荷の後の変更・取消しの申請を有人案件にする（US-05 AC6。ADR-025。Bolt 66）。予約からの引き継ぎで、利用者の画面の操作ではない。
 *
 * @param bookingId 予約 ID
 * @param trackingNumber 追跡番号
 * @param shipperCompanyId 荷主企業
 * @param requestNo 申請番号
 * @param cancellation 取消しの申請なら真
 * @param bookingVersionNo 現在の合意の予約版の番号
 * @param detail 申請の内容と理由
 * @param requestedBy 申請した荷主担当者
 */
@Command
public record OpenAmendmentCaseCommand(
        UUID bookingId,
        TrackingNumber trackingNumber,
        CompanyId shipperCompanyId,
        int requestNo,
        boolean cancellation,
        int bookingVersionNo,
        String detail,
        UserId requestedBy) {

    public OpenAmendmentCaseCommand {
        Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(requestedBy, "requestedBy");
    }
}

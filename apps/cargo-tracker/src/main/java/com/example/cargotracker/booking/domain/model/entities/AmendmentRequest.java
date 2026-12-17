package com.example.cargotracker.booking.domain.model.entities;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecision;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentHandover;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.shared.annotation.ddd.Entity;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 変更・取消申請。本予約の後の荷主の申請（US-05 AC3。Bolt 64）。申請番号は予約の中の 1 からの連番。
 *
 * @param requestNo 申請番号
 * @param kind 種類
 * @param status 状態
 * @param detail 内容と理由
 * @param requestedBy 申請した荷主担当者の利用者 ID
 * @param requestedAt 申請した時刻
 * @param decision 営業の判断の記録（承認待ちと引き継ぎなら空）
 * @param handover 有人対応への引き継ぎの記録（引き継いでいなければ空）
 */
@Entity
public record AmendmentRequest(
        int requestNo,
        AmendmentKind kind,
        AmendmentStatus status,
        String detail,
        UUID requestedBy,
        UtcInstant requestedAt,
        Optional<AmendmentDecision> decision,
        Optional<AmendmentHandover> handover) {

    /** 判断の前の申請。 */
    public AmendmentRequest(
            int requestNo,
            AmendmentKind kind,
            AmendmentStatus status,
            String detail,
            UUID requestedBy,
            UtcInstant requestedAt) {
        this(requestNo, kind, status, detail, requestedBy, requestedAt, Optional.empty(), Optional.empty());
    }

    /** 引き継いでいない申請。 */
    public AmendmentRequest(
            int requestNo,
            AmendmentKind kind,
            AmendmentStatus status,
            String detail,
            UUID requestedBy,
            UtcInstant requestedAt,
            Optional<AmendmentDecision> decision) {
        this(requestNo, kind, status, detail, requestedBy, requestedAt, decision, Optional.empty());
    }

    public AmendmentRequest {
        if (requestNo < 1) {
            throw new IllegalArgumentException("申請番号は 1 以上です: " + requestNo);
        }
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(requestedBy, "requestedBy");
        Objects.requireNonNull(requestedAt, "requestedAt");
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(handover, "handover");
        if (handover.isPresent() != (status == AmendmentStatus.ESCALATED)) {
            throw new IllegalArgumentException("引き継ぎの記録は、引き継いだ申請だけが持ちます: " + status);
        }
    }

    /** 判断を記録した申請（状態は承認か却下）。 */
    public AmendmentRequest decided(AmendmentStatus decidedStatus, AmendmentDecision recorded) {
        if (decidedStatus == AmendmentStatus.PENDING || decidedStatus == AmendmentStatus.ESCALATED) {
            throw new IllegalArgumentException("判断の状態は承認か却下です");
        }
        return new AmendmentRequest(
                requestNo, kind, decidedStatus, detail, requestedBy, requestedAt, Optional.of(recorded));
    }

    /** 有人対応へ引き継いだ申請（判断者はいない。B-INV-07）。 */
    public AmendmentRequest handedOver(AmendmentHandover recorded) {
        if (status != AmendmentStatus.PENDING) {
            throw new IllegalStateException("承認待ちでない申請は引き継げません: " + requestNo);
        }
        return new AmendmentRequest(
                requestNo,
                kind,
                AmendmentStatus.ESCALATED,
                detail,
                requestedBy,
                requestedAt,
                Optional.empty(),
                Optional.of(recorded));
    }
}

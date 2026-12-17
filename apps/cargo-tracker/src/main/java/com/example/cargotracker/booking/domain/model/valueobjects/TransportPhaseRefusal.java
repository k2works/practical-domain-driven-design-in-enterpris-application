package com.example.cargotracker.booking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 輸送段階を進めない理由。集荷・引渡しの通知で予約の状態と輸送段階を進めないとき（Bolt 39g2。【業務の判断】(am)）。取消済みの予約は進めない。
 * 変更中の予約は、段だけ進めて状態は変更中のままにする（US-05 AC4。Bolt 101-2、CP-5）。
 */
@ValueObject
public enum TransportPhaseRefusal {
    /** 取消済みの予約。 */
    BOOKING_CANCELLED
}

package com.example.cargotracker.identity.domain.model.valueobjects;

/**
 * 参照許可の状態（データモデル {@code access_grant.status}。US-19。W14 の Bolt 90）。Bolt 90 は招待（{@link #INVITED}）まで作る。
 * 受諾（{@link #ACTIVE}）は Bolt 91、取消し（{@link #REVOKED}）は Bolt 92（いずれも W14）。
 */
public enum AccessGrantStatus {
    /** 招待した（荷受人はまだ受諾していない）。 */
    INVITED,
    /** 受諾して、荷受人が予約を参照できる。 */
    ACTIVE,
    /** 荷主担当者が取り消した。 */
    REVOKED,
    /** 受諾されないまま有効期間を過ぎた。 */
    EXPIRED;

    /** 同じ予約・荷受人に重ねて招待できない状態か（IA-INV-05）。 */
    public boolean isOpen() {
        return this == INVITED || this == ACTIVE;
    }
}

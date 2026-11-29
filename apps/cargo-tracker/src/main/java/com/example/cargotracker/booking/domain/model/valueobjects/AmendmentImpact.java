package com.example.cargotracker.booking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 変更の影響。承認する営業担当者が示す、料金と経路への影響（US-05 AC4。Bolt 65-1）。
 *
 * @param priceAffected 料金に影響する（再見積りと荷主の再承認が必要）
 * @param routeAffected 経路に影響する（経路の再設計が必要）
 */
@ValueObject
public record AmendmentImpact(boolean priceAffected, boolean routeAffected) {

    /** 影響がない。 */
    public static final AmendmentImpact NONE = new AmendmentImpact(false, false);

    /** どちらかに影響するか（予約を変更中にする）。 */
    public boolean any() {
        return priceAffected || routeAffected;
    }
}

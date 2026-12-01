package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;

/**
 * 訂正の値。訂正で直す主要実績の種類・場所・発生時刻（Bolt 73。出典は直さない）。
 *
 * @param kind 種類
 * @param location 場所
 * @param occurredAt 発生時刻
 */
@ValueObject
public record CorrectedMilestoneValue(MilestoneKind kind, Location location, UtcInstant occurredAt) {

    public CorrectedMilestoneValue {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}

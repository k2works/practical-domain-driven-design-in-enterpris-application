package com.example.cargotracker.identity.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.Optional;

/**
 * 監査証跡の検索の条件。発生時刻の範囲と、任意の対象の種類と ID（US-17。Bolt 68）。
 *
 * @param from この時刻以後（含む）
 * @param until この時刻より前（含まない）
 * @param targetType 対象の種類（指定しなければ空。空なら対象のない記録も含む）
 * @param targetId 対象の ID（指定しなければ空。指定するときは種類も要る）
 */
@ValueObject
public record AuditSearchCriteria(
        UtcInstant from, UtcInstant until, Optional<String> targetType, Optional<String> targetId) {

    public AuditSearchCriteria {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(until, "until");
        Objects.requireNonNull(targetType, "targetType");
        Objects.requireNonNull(targetId, "targetId");
        if (targetId.isPresent() && targetType.isEmpty()) {
            throw new IllegalArgumentException("対象の ID の指定には対象の種類が要る");
        }
    }
}

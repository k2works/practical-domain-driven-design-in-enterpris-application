package com.example.cargotracker.routing.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import java.util.Objects;

/**
 * 再設計で作った経路版の由来。前の版の番号と、引き継いだ再設計条件（US-08 AC1・AC3。Bolt 83）。再設計で作った版だけが持つ。
 *
 * @param previousRouteVersionNo 前の経路版番号（自分より小さい）
 * @param condition 引き継いだ再設計条件
 */
@ValueObject
public record RedesignOrigin(int previousRouteVersionNo, RedesignCondition condition) {

    public RedesignOrigin {
        if (previousRouteVersionNo < 1) {
            throw new IllegalArgumentException("前の経路版番号は 1 以上です: " + previousRouteVersionNo);
        }
        Objects.requireNonNull(condition, "condition");
    }
}

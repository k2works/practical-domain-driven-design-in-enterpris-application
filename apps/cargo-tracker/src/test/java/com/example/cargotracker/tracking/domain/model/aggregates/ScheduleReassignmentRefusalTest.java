package com.example.cargotracker.tracking.domain.model.aggregates;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 追跡が予定の置き換えを拒否した理由のうち、ずれが残り人の対応が要るもの（W13 の H-3。Bolt 88。CP-88-1）。 */
class ScheduleReassignmentRefusalTest {

    @ParameterizedTest
    @CsvSource({
        "BOOKING_CANCELLED, false",
        "TRACKING_COMPLETED, false",
        "PREVIOUS_VERSION_MISMATCH, true",
        "EXECUTED_LEG_CHANGED, true"
    })
    void ずれの原因になる理由だけが人の対応を要する(ScheduleReassignmentRefusal refusal, boolean requiresAttention) {
        assertThat(refusal.requiresAttention()).isEqualTo(requiresAttention);
    }
}

package com.example.cargotracker.externaldata.domain.model.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 停止期間の不変条件（Bolt 77、US-15 AC1、CP-77-1）。 */
class OutageTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000770001");
    private static final UUID SOURCE = UUID.fromString("00000000-0000-0000-0000-000000770002");
    private static final UUID STEWARD = UUID.fromString("00000000-0000-0000-0000-000000770003");
    private static final Instant START = Instant.parse("2026-12-02T01:00:00Z");

    @Test
    void 終わりのない停止は続いている() {
        Outage outage = Outage.start(ID, SOURCE, START, STEWARD);

        assertThat(outage.open()).isTrue();
        assertThat(outage.endedAt()).isNull();
        assertThat(outage.endedBy()).isNull();
    }

    @Test
    void 終わりを記録すると続いていない() {
        Outage ended = Outage.start(ID, SOURCE, START, STEWARD).end(STEWARD, START.plusSeconds(60));

        assertThat(ended.open()).isFalse();
        assertThat(ended.endedAt()).isEqualTo(START.plusSeconds(60));
    }

    @Test
    void 終わりは開始より後でなければならない() {
        Outage outage = Outage.start(ID, SOURCE, START, STEWARD);

        Instant before = START.minusSeconds(1);

        assertThatThrownBy(() -> outage.end(STEWARD, START)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> outage.end(STEWARD, before)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 終わった停止をもう一度終わらせない() {
        Outage ended = Outage.start(ID, SOURCE, START, STEWARD).end(STEWARD, START.plusSeconds(60));

        Instant later = START.plusSeconds(120);

        assertThatThrownBy(() -> ended.end(STEWARD, later)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 終わりの時刻と記録した人は一緒に持つ() {
        Instant endedAt = START.plusSeconds(1);

        assertThatThrownBy(() -> new Outage(ID, SOURCE, START, STEWARD, endedAt, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Outage(ID, SOURCE, START, STEWARD, null, STEWARD))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

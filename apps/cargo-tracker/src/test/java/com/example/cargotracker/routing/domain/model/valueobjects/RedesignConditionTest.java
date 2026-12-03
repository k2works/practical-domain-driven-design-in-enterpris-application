package com.example.cargotracker.routing.domain.model.valueobjects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 再設計条件（US-08 AC3。Bolt 83）。理由の区分と旧情報版を、1 つの文字列（redesign_cause）で保存して読み戻せる。 */
class RedesignConditionTest {

    private static final RedesignCondition CONDITION = new RedesignCondition(
            List.of(RedesignReasonCode.DEADLINE_EXCEEDED, RedesignReasonCode.CONNECTION_TOO_SHORT),
            List.of("V-201@1", "V-301@1"));

    @Test
    void 理由の区分と旧情報版を1つの文字列にして読み戻せる() {
        assertThat(CONDITION.serialize()).isEqualTo("DEADLINE_EXCEEDED CONNECTION_TOO_SHORT;V-201@1 V-301@1");
        assertThat(RedesignCondition.parse(CONDITION.serialize())).isEqualTo(CONDITION);
    }

    @Test
    void 旧情報版が空でも読み戻せる() {
        RedesignCondition noVersions = new RedesignCondition(List.of(RedesignReasonCode.VOYAGE_UNAVAILABLE), List.of());

        assertThat(RedesignCondition.parse(noVersions.serialize())).isEqualTo(noVersions);
    }

    @Test
    void 理由がないか重なるか形が違えば拒否する() {
        List<String> versions = List.of("V-1@1");
        List<RedesignReasonCode> duplicated =
                List.of(RedesignReasonCode.NOT_CONNECTABLE, RedesignReasonCode.NOT_CONNECTABLE);
        List<RedesignReasonCode> noReasons = List.of();
        List<String> noVersions = List.of();

        assertThatThrownBy(() -> new RedesignCondition(noReasons, versions))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RedesignCondition(duplicated, noVersions))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RedesignCondition.parse("区切りがない")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 旧情報版に空白と区切りは使えない() {
        List<RedesignReasonCode> reasons = List.of(RedesignReasonCode.NOT_CONNECTABLE);

        List<String> withSpace = List.of("V 1@1");
        List<String> withSeparator = List.of("V;1@1");
        List<String> blank = List.of(" ");

        assertThatThrownBy(() -> new RedesignCondition(reasons, withSpace))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RedesignCondition(reasons, withSeparator))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RedesignCondition(reasons, blank)).isInstanceOf(IllegalArgumentException.class);
    }
}

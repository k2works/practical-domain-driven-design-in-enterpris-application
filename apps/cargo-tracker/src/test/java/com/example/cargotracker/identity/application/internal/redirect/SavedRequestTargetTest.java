package com.example.cargotracker.identity.application.internal.redirect;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 覚えた要求の URL から、移り先（パスと query）だけを取り出す（#49、Bolt 114）。 */
class SavedRequestTargetTest {

    @ParameterizedTest(name = "{0} は {1} へ移る")
    @CsvSource({
        "http://evil.example/staff/bookings?continue, /staff/bookings?continue",
        "https://evil.example:8443/a/b?stage=2&continue, /a/b?stage=2&continue",
        // query の中の URL は、そのまま残す
        "http://localhost/a?next=http://evil.example/b, /a?next=http://evil.example/b",
        // 先頭の連続するスラッシュは、別のホストへの移動と読まれるので 1 つにする
        "http://localhost//evil.example/b, /evil.example/b",
        "http://localhost, /",
        "/staff/bookings?continue, /staff/bookings?continue",
        "/, /",
    })
    void スキームとホストを落とす(String saved, String expected) {
        assertThat(SavedRequestTarget.pathAndQuery(saved)).isEqualTo(expected);
    }
}

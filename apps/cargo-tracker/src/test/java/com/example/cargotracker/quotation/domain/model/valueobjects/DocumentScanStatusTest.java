package com.example.cargotracker.quotation.domain.model.valueobjects;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class DocumentScanStatusTest {

    @Test
    void 開けるのは検査済みだけ() {
        assertThat(Arrays.stream(DocumentScanStatus.values()).filter(DocumentScanStatus::openable))
                .containsExactly(DocumentScanStatus.CLEAN);
    }

    @Test
    void 状態ごとに画面に出す文言がある() {
        assertThat(DocumentScanStatus.PENDING.label()).isEqualTo("検査中");
        assertThat(DocumentScanStatus.CLEAN.label()).isEqualTo("検査済み");
        assertThat(DocumentScanStatus.INFECTED.label()).isEqualTo("拒否");
        assertThat(DocumentScanStatus.UNSCANNABLE.label()).isEqualTo("検査できません");
        assertThat(Arrays.stream(DocumentScanStatus.values()).filter(status -> !status.openable()))
                .allSatisfy(status -> assertThat(status.guidance()).isNotBlank());
    }
}

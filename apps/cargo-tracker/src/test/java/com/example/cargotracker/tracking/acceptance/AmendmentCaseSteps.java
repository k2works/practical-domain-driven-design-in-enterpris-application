package com.example.cargotracker.tracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.aggregates.ServiceCase;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServiceCaseKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServicePriority;
import io.cucumber.java.ja.かつ;

/**
 * 集荷の後の変更・取消しの申請から起票した有人案件（US-05 AC6。Bolt 66）のステップ定義。起票は、本番と同じ追跡の公開 API の実装と
 * システムの起票を通る（ADR-025）。
 */
public class AmendmentCaseSteps {

    private final InMemoryServiceCaseRepository cases;

    public AmendmentCaseSteps(InMemoryServiceCaseRepository cases) {
        this.cases = cases;
    }

    @かつ("申請 {int} の有人案件は変更・取消しの優先度の高い営業部の案件で、内容に {string} と {string} を含む")
    public void 有人案件の内容(int requestNo, String heading, String detail) {
        assertThat(cases.cases.values()).singleElement().satisfies(serviceCase -> {
            assertThat(serviceCase.kind()).isEqualTo(ServiceCaseKind.AMENDMENT);
            assertThat(serviceCase.priority()).isEqualTo(ServicePriority.HIGH);
            assertThat(serviceCase.department()).isEqualTo("営業部");
            assertThat(serviceCase.cause()).startsWith(heading).contains(detail);
            assertThat(serviceCase.shipperCompanyId()).isPresent();
            assertThat(serviceCase.bookingId()).isPresent();
            assertThat(serviceCase.trackingNumber()).isPresent();
            assertThat(serviceCase.oldVersionRef()).contains("予約版 1");
            assertThat(serviceCase.newVersionRef()).contains("申請 " + requestNo + "（新しい版なし）");
        });
    }

    @かつ("有人案件は {int} 件である")
    public void 有人案件の件数(int count) {
        assertThat(cases.cases.values()).extracting(ServiceCase::number).hasSize(count);
    }
}

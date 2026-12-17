package com.example.cargotracker.quotation.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestRepository;
import com.example.cargotracker.quotation.domain.model.aggregates.RequiredDocumentStorage;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestSummary;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * 荷主の見積依頼の一覧（C-02）のページ分割（#57。SCL-04 の量で全件を描画すると p95 14.8 秒になった）。1 ページ
 * {@link TransportRequestQueryService#PAGE_SIZE} 件で、範囲外の頁は端の頁に丸める。
 */
class TransportRequestQueryServicePageTest {

    private static final CompanyId SHIPPER = new CompanyId(UUID.randomUUID());
    private static final CompanyId OTHER = new CompanyId(UUID.randomUUID());

    private final InMemoryTransportRequestRepository repository = new InMemoryTransportRequestRepository();
    private final TransportRequestQueryService service =
            new TransportRequestQueryService(repository, mock(RequiredDocumentStorage.class));

    private void submit(CompanyId shipper, int sequence) {
        repository.save(TransportRequest.submit(
                new TransportRequestId(UUID.randomUUID()),
                new TransportRequestNumber(2026, sequence),
                shipper,
                ShipmentTermsFixture.generalCargo(),
                new UserId(UUID.randomUUID()),
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z").plusSeconds(sequence))));
    }

    private void submitMany(CompanyId shipper, int from, int count) {
        IntStream.range(from, from + count).forEach(sequence -> submit(shipper, sequence));
    }

    @Test
    void 件数が頁の大きさを超えると頁に分け新しい順の窓を返す() {
        submitMany(SHIPPER, 1, 120);

        TransportRequestPage first = service.findPage(SHIPPER, 1);
        TransportRequestPage second = service.findPage(SHIPPER, 2);
        TransportRequestPage third = service.findPage(SHIPPER, 3);

        assertThat(TransportRequestQueryService.PAGE_SIZE).isEqualTo(50);
        assertThat(first.total()).isEqualTo(120);
        assertThat(first.pageCount()).isEqualTo(3);
        assertThat(first.items()).hasSize(50);
        assertThat(first.items().getFirst().number())
                .as("最初の提出時刻の新しい順")
                .isEqualTo(new TransportRequestNumber(2026, 120));
        assertThat(second.items()).hasSize(50);
        assertThat(second.items().getFirst().number()).isEqualTo(new TransportRequestNumber(2026, 70));
        assertThat(third.items()).hasSize(20);
        assertThat(third.items().getLast().number()).isEqualTo(new TransportRequestNumber(2026, 1));
        assertThat(first.hasPrevious()).isFalse();
        assertThat(first.hasNext()).isTrue();
        assertThat(third.hasPrevious()).isTrue();
        assertThat(third.hasNext()).isFalse();
    }

    @Test
    void 範囲外の頁は端の頁に丸める() {
        submitMany(SHIPPER, 1, 120);

        assertThat(service.findPage(SHIPPER, 0).page()).as("0 以下は 1 頁目").isEqualTo(1);
        assertThat(service.findPage(SHIPPER, -5).page()).isEqualTo(1);
        TransportRequestPage beyond = service.findPage(SHIPPER, 99);
        assertThat(beyond.page()).as("大きすぎる頁は最後の頁").isEqualTo(3);
        assertThat(beyond.items()).hasSize(20);
    }

    @Test
    void 依頼がなければ1頁目で空を返し頁の数は1にする() {
        TransportRequestPage empty = service.findPage(SHIPPER, 1);

        assertThat(empty.items()).isEmpty();
        assertThat(empty.page()).isEqualTo(1);
        assertThat(empty.pageCount()).isEqualTo(1);
        assertThat(empty.total()).isZero();
        assertThat(empty.hasPrevious()).isFalse();
        assertThat(empty.hasNext()).isFalse();
    }

    @Test
    void ちょうど頁の大きさの件数なら頁は1つで他社の依頼は含めない() {
        submitMany(SHIPPER, 1, 50);
        submitMany(OTHER, 1000, 5);

        TransportRequestPage page = service.findPage(SHIPPER, 1);

        assertThat(page.pageCount()).isEqualTo(1);
        assertThat(page.total()).isEqualTo(50);
        assertThat(page.items())
                .extracting(TransportRequestSummary::number)
                .doesNotContain(new TransportRequestNumber(2026, 1000));
    }
}

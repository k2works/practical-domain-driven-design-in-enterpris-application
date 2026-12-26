package com.example.cargotracker.quotation.interfaces.api.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.cargotracker.quotation.application.internal.queryservices.QuotationQueryService;
import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.QuotationRepository;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequestRepository;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.interfaces.api.AwaitingApprovalQuotation;
import com.example.cargotracker.shared.domain.CompanyId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 荷主の承認を待つ見積りの照会（見積りの公開 API。D-203。Bolt 121-2）。承認できるかは集約に問い合わせ、見積り番号が最大のものを返す。 */
class AwaitingApprovalQuotationQueryAdapterTest {

    private static final UUID SHIPPER = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    private static final UUID OTHER_COMPANY = UUID.fromString("00000000-0000-0000-0000-00000000c999");

    private final TransportRequestRepository requests = mock(TransportRequestRepository.class);
    private final QuotationRepository quotations = mock(QuotationRepository.class);
    private final AwaitingApprovalQuotationQueryAdapter adapter = new AwaitingApprovalQuotationQueryAdapter(
            new QuotationQueryService(requests, quotations),
            Clock.fixed(Instant.parse("2026-10-09T01:00:00Z"), ZoneOffset.UTC));

    private void given(Quotation... found) {
        TransportRequest request = mock(TransportRequest.class);
        when(request.id()).thenReturn(new TransportRequestId(UUID.randomUUID()));
        when(requests.findByNumber(any(), eq(new CompanyId(SHIPPER)))).thenReturn(Optional.of(request));
        when(quotations.findByTransportRequestId(any())).thenReturn(List.of(found));
    }

    private static Quotation quotation(int no, QuotationRejection rejection) {
        Quotation quotation = mock(Quotation.class);
        when(quotation.quotationNo()).thenReturn(no);
        when(quotation.isVisibleToShipper()).thenReturn(true);
        when(quotation.approvalRejectionAt(any())).thenReturn(Optional.ofNullable(rejection));
        return quotation;
    }

    @Test
    void 承認できる見積りのうち見積り番号が最大のものを返す() {
        given(
                quotation(1, QuotationRejection.REPLACED),
                quotation(2, null),
                quotation(3, QuotationRejection.EXPIRED),
                quotation(4, null));

        assertThat(adapter.find("TR-2026-0001", SHIPPER)).contains(new AwaitingApprovalQuotation(4));
    }

    @Test
    void 承認できる見積りがなければ空にする() {
        given(quotation(1, QuotationRejection.ALREADY_APPROVED));

        assertThat(adapter.find("TR-2026-0001", SHIPPER)).isEmpty();
    }

    @Test
    void 他社の荷主企業には見積依頼が見つからず_形式の違う業務番号も見つからない() {
        given(quotation(1, null));

        assertThat(adapter.find("TR-2026-0001", SHIPPER)).contains(new AwaitingApprovalQuotation(1));
        assertThat(adapter.find("TR-2026-0001", OTHER_COMPANY)).isEmpty();
        assertThat(adapter.find("abc", SHIPPER)).isEmpty();
    }
}

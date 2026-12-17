package com.example.cargotracker.quotation.interfaces.api.internal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.quotation.acceptance.InMemoryQuotationRepository;
import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestRepository;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationCommandService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestScope;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 予約の変更の取りやめで見積りを無効にする入口（Bolt 108。F-8）。予約が持つ番号は必ず正しい形なので、誤りは呼び出しの誤りとして例外にする。 */
class AmendmentRequoteCancellationAdapterTest {

    private final AmendmentRequoteCancellationAdapter adapter =
            new AmendmentRequoteCancellationAdapter(new QuotationCommandService(
                    new InMemoryQuotationRepository(),
                    event -> {},
                    Clock.fixed(Instant.parse("2026-10-05T04:00:00Z"), ZoneOffset.UTC),
                    new StaffTransportRequestScope(new InMemoryTransportRequestRepository()),
                    entry -> {}));

    private static final AuthenticatedActor OPERATOR =
            AuthenticatedActorFixture.salesHandling(new UserId(UUID.randomUUID()), new CompanyId(UUID.randomUUID()));

    @Test
    void 輸送要求の番号の形が誤りなら例外にする() {
        assertThatThrownBy(() -> adapter.voidRequoted("abc", UUID.randomUUID(), OPERATOR))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

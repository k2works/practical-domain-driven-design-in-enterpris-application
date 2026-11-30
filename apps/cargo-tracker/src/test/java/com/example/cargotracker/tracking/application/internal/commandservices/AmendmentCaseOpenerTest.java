package com.example.cargotracker.tracking.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.commands.OpenAmendmentCaseCommand;
import com.example.cargotracker.tracking.domain.model.aggregates.CountingServiceCaseNumberIssuer;
import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessCalendarNotRegisteredException;
import com.example.cargotracker.tracking.domain.model.valueobjects.CaseNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 集荷の後の申請の有人案件の内容と冪等（US-05 AC6。Bolt 66。台帳 D-174）。 */
class AmendmentCaseOpenerTest {

    private static final String HEADING = "集荷の後の取消しの申請（追跡番号 CTABCDEFGH2345、申請 1）\n";

    private final InMemoryServiceCaseRepository repository = new InMemoryServiceCaseRepository();
    private final AmendmentCaseOpener opener = new AmendmentCaseOpener(new SystemServiceCaseOpener(
            repository,
            new CountingServiceCaseNumberIssuer(),
            (from, to) -> {
                throw new BusinessCalendarNotRegisteredException(from);
            },
            Clock.fixed(Instant.parse("2026-11-01T03:00:00Z"), ZoneOffset.UTC)));

    private static OpenAmendmentCaseCommand command(String detail) {
        return new OpenAmendmentCaseCommand(
                UUID.fromString("00000000-0000-0000-0000-000000066001"),
                new TrackingNumber("CTABCDEFGH2345"),
                new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000066002")),
                1,
                true,
                1,
                detail,
                new UserId(UUID.fromString("00000000-0000-0000-0000-000000066003")));
    }

    @Test
    void 内容が四千文字を超える分は切って続きが申請にあることを示す() {
        CaseNumber number = opener.open(command("𠮷".repeat(4000)));

        String cause = repository.cases.get(number.value()).cause();
        assertThat(cause.codePointCount(0, cause.length())).isEqualTo(4000);
        assertThat(cause)
                .startsWith("集荷の後の取消しの申請（追跡番号 CTABCDEFGH2345、申請 1）\n𠮷")
                .endsWith("𠮷…（続きは予約の申請に残っています）");
    }

    @Test
    void 見出しと内容がちょうど四千文字なら切らない() {
        int room = 4000 - HEADING.length();

        CaseNumber number = opener.open(command("あ".repeat(room)));

        assertThat(repository.cases.get(number.value()).cause()).isEqualTo(HEADING + "あ".repeat(room));
    }

    @Test
    void 見出しと内容が四千文字を一文字超えたら切る() {
        CaseNumber number = opener.open(command("あ".repeat(4001 - HEADING.length())));

        assertThat(repository.cases.get(number.value()).cause()).hasSize(4000).endsWith("…（続きは予約の申請に残っています）");
    }

    @Test
    void 同じ申請からは二件目を起票せず起票済みの受付番号を返す() {
        CaseNumber first = opener.open(command("出荷を取りやめた"));

        assertThat(opener.open(command("出荷を取りやめた"))).isEqualTo(first);
        assertThat(repository.cases).hasSize(1);
    }
}

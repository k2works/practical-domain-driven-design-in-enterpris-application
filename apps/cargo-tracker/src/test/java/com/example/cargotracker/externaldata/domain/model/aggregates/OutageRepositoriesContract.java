package com.example.cargotracker.externaldata.domain.model.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource.ApprovalStatus;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * 停止期間と手動情報のリポジトリの契約（Bolt 77、CP-77-1）。メモリ・H2・PostgreSQL が同じ振る舞いを持つことを確かめる。時刻はマイクロ秒の精度で書く。
 * 実装は {@link #given(DataSource)} で情報源を入れる。
 */
@Transactional
public abstract class OutageRepositoriesContract {

    private static final UUID STEWARD = UUID.fromString("00000000-0000-0000-0000-000000770201");
    private static final Instant START = Instant.parse("2026-12-02T01:00:00.123456Z");

    protected abstract OutageRepository outages();

    protected abstract ManualEntryRepository entries();

    /** 続いている停止の 2 件目を拒む実装か（H2 は部分一意索引がないので false）。 */
    protected boolean enforcesSingleOpenOutage() {
        return true;
    }

    /** 情報源を入れる（外部キーの前提）。 */
    protected abstract void given(DataSource source);

    private DataSource source() {
        DataSource source =
                new DataSource(UUID.randomUUID(), "契約の提供元 " + UUID.randomUUID(), "MILESTONE", ApprovalStatus.APPROVED);
        given(source);
        return source;
    }

    private Outage open(DataSource source, Instant startedAt) {
        Outage outage = Outage.start(UUID.randomUUID(), source.id(), startedAt, STEWARD);
        outages().add(outage);
        return outage;
    }

    @Test
    void 追加した停止を引ける() {
        DataSource source = source();
        Outage outage = open(source, START);

        assertThat(outages().findById(outage.id())).contains(outage);
        assertThat(outages().findByIdForUpdate(outage.id())).contains(outage);
        assertThat(outages().findOpenByDataSource(source.id())).contains(outage);
        assertThat(outages().findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void 同じ情報源の続いている停止は2件目を足せない() {
        assumeTrue(enforcesSingleOpenOutage());
        DataSource source = source();
        open(source, START);

        OutageRepository repository = outages();
        Outage second = Outage.start(UUID.randomUUID(), source.id(), START.plusSeconds(60), STEWARD);

        assertThatThrownBy(() -> repository.add(second)).isInstanceOf(DuplicateOpenOutageException.class);
    }

    @Test
    void 違う情報源の停止は並べて続けられる() {
        open(source(), START);

        assertThat(open(source(), START)).isNotNull();
    }

    @Test
    void 復旧を記録すると続いていない() {
        DataSource source = source();
        Outage outage = open(source, START);
        Outage ended = outage.end(STEWARD, START.plusSeconds(3600));

        assertThat(outages().end(ended)).isTrue();

        assertThat(outages().findById(outage.id())).contains(ended);
        assertThat(outages().findOpenByDataSource(source.id())).isEmpty();
    }

    @Test
    void 終わった停止はもう一度終わらせられない() {
        Outage outage = open(source(), START);
        Outage ended = outage.end(STEWARD, START.plusSeconds(3600));
        outages().end(ended);

        assertThat(outages().end(outage.end(STEWARD, START.plusSeconds(7200)))).isFalse();

        assertThat(outages().findById(outage.id())).contains(ended);
    }

    @Test
    void 終わった後なら同じ情報源の停止をもう一度足せる() {
        DataSource source = source();
        Outage first = open(source, START);
        outages().end(first.end(STEWARD, START.plusSeconds(3600)));

        Outage second = open(source, START.plusSeconds(7200));

        assertThat(outages().findOpenByDataSource(source.id())).contains(second);
    }

    @Test
    void 停止は開始の新しい順に並ぶ() {
        DataSource source = source();
        Outage older = open(source, START);
        outages().end(older.end(STEWARD, START.plusSeconds(60)));
        Outage newer = open(source, START.plusSeconds(3600));

        List<Outage> all = outages().findAll().stream()
                .filter(outage -> outage.dataSourceId().equals(source.id()))
                .toList();

        assertThat(all).extracting(Outage::id).containsExactly(newer.id(), older.id());
    }

    @Test
    void 手動情報を追加して停止ごとに入力の新しい順で引ける() {
        DataSource source = source();
        Outage outage = open(source, START);
        ManualEntry first = entry(outage, START.plusSeconds(60), "V1");
        ManualEntry second = entry(outage, START.plusSeconds(120), "V2");
        entries().add(first);
        entries().add(second);

        assertThat(entries().findById(first.id())).contains(first);
        assertThat(entries().findByOutage(outage.id())).containsExactly(second, first);
        assertThat(entries().findByOutage(UUID.randomUUID())).isEmpty();
        assertThat(entries().findById(UUID.randomUUID())).isEmpty();
    }

    private static ManualEntry entry(Outage outage, Instant enteredAt, String key) {
        return ManualEntry.register(
                UUID.randomUUID(), outage, "電話", STEWARD, enteredAt, ManualEntryTargetType.VOYAGE, key, "内容 " + key);
    }
}

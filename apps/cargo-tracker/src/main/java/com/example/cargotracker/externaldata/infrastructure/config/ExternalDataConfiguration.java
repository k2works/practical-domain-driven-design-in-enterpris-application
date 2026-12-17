package com.example.cargotracker.externaldata.infrastructure.config;

import com.example.cargotracker.externaldata.application.internal.commandservices.IngestionService;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageService;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReceivedRecordDecisionService;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationService;
import com.example.cargotracker.externaldata.application.internal.queryservices.IngestibleDataSourceQueryService;
import com.example.cargotracker.externaldata.application.internal.queryservices.IngestionSummaryQueryService;
import com.example.cargotracker.externaldata.application.internal.queryservices.MissingIngestionQueryService;
import com.example.cargotracker.externaldata.application.internal.queryservices.OutageQueryService;
import com.example.cargotracker.externaldata.application.internal.queryservices.PilotReadinessQueryService;
import com.example.cargotracker.externaldata.application.internal.queryservices.UndecidedRecordQueryService;
import com.example.cargotracker.externaldata.domain.model.aggregates.AdoptedValueRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ExternalPayloadStorage;
import com.example.cargotracker.externaldata.domain.model.aggregates.ExternalRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.IngestionRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecordDecisionRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepository;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 外部データコンテキストの組み立て（Bolt 39b）。アプリケーションサービスは部品探索の外なので、ここで {@code @Bean} として組む
 * （CargoTrackerApplication、2026-10-03 の人の決定）。
 */
@Configuration(proxyBeanMethods = false)
public class ExternalDataConfiguration {

    @Bean
    PilotReadinessQueryService pilotReadinessQueryService(DataSourceRepository dataSources) {
        return new PilotReadinessQueryService(dataSources);
    }

    /** 当日の取込の不足の照会（FRS-04。Bolt 58）。 */
    @Bean
    MissingIngestionQueryService missingIngestionQueryService(
            DataSourceRepository dataSources, IngestionRepository ingestions, Clock clock) {
        return new MissingIngestionQueryService(dataSources, ingestions, clock);
    }

    /** S-16 の選ぶ画面の照会（Bolt 39c）。 */
    @Bean
    IngestibleDataSourceQueryService ingestibleDataSourceQueryService(DataSourceRepository dataSources) {
        return new IngestibleDataSourceQueryService(dataSources);
    }

    /** S-16 の結果の画面の照会（Bolt 39c）。 */
    @Bean
    IngestionSummaryQueryService ingestionSummaryQueryService(
            IngestionRepository ingestions,
            DataSourceRepository dataSources,
            ReceivedRecordRepository receivedRecords) {
        return new IngestionSummaryQueryService(ingestions, dataSources, receivedRecords);
    }

    /** S-17 の判断を待つ隔離の一覧と判断の画面の照会（Bolt 39d。この外部版の採用値は Bolt 39d3）。 */
    @Bean
    UndecidedRecordQueryService undecidedRecordQueryService(
            ReceivedRecordRepository receivedRecords,
            IngestionRepository ingestions,
            DataSourceRepository dataSources,
            AdoptedValueRepository adoptedValues) {
        return new UndecidedRecordQueryService(receivedRecords, ingestions, dataSources, adoptedValues);
    }

    /** S-17 の隔離の却下（Bolt 39d2）と採用（Bolt 39d3b）。 */
    @Bean
    @SuppressWarnings("java:S107") // 判断のサービスの組み立ての入口（前例 ingestionService）
    ReceivedRecordDecisionService receivedRecordDecisionService(
            ReceivedRecordRepository receivedRecords,
            ReceivedRecordDecisionRepository decisions,
            IngestionRepository ingestions,
            DataSourceRepository dataSources,
            ExternalRecordRepository externalRecords,
            AdoptedValueRepository adoptedValues,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        return new ReceivedRecordDecisionService(
                receivedRecords,
                decisions,
                ingestions,
                dataSources,
                externalRecords,
                adoptedValues,
                eventPublisher,
                clock);
    }

    /** S-18 の連携停止の記録と手動情報の登録（Bolt 77）。 */
    @Bean
    OutageService outageService(
            OutageRepository outages, ManualEntryRepository entries, DataSourceRepository dataSources, Clock clock) {
        return new OutageService(outages, entries, dataSources, clock);
    }

    /** S-18 の復旧照合（Bolt 78）。 */
    @Bean
    ReconciliationService reconciliationService(
            OutageRepository outages,
            ManualEntryRepository entries,
            DataSourceRepository dataSources,
            ReceivedRecordRepository receivedRecords,
            RecoveryReconciliationRepository reconciliations,
            Clock clock) {
        return new ReconciliationService(outages, entries, dataSources, receivedRecords, reconciliations, clock);
    }

    /** S-18 の停止の一覧と詳細（Bolt 77）。 */
    @Bean
    OutageQueryService outageQueryService(
            OutageRepository outages,
            ManualEntryRepository entries,
            DataSourceRepository dataSources,
            RecoveryReconciliationRepository reconciliations) {
        return new OutageQueryService(outages, entries, dataSources, reconciliations);
    }

    @Bean
    IngestionService ingestionService(
            DataSourceRepository dataSources,
            IngestionRepository ingestions,
            ExternalRecordRepository externalRecords,
            ReceivedRecordRepository receivedRecords,
            AdoptedValueRepository adoptedValues,
            ExternalPayloadStorage payloadStorage,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        return new IngestionService(
                dataSources,
                ingestions,
                externalRecords,
                receivedRecords,
                adoptedValues,
                payloadStorage,
                eventPublisher,
                clock);
    }
}

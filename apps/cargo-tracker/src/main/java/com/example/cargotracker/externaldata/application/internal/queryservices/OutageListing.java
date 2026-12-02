package com.example.cargotracker.externaldata.application.internal.queryservices;

import java.util.List;

/**
 * 停止の一覧と、開始を記録できる情報源（S-18。Bolt 77）。
 *
 * @param startableSources 開始を記録できる情報源（承認済みか停止中。提供元・原本種別の順）
 * @param outages 停止（開始の新しい順）
 */
public record OutageListing(List<StartableSource> startableSources, List<OutageSummary> outages) {

    public OutageListing {
        startableSources = List.copyOf(startableSources);
        outages = List.copyOf(outages);
    }
}

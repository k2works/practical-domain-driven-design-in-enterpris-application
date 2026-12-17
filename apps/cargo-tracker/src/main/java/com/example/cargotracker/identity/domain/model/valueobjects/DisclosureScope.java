package com.example.cargotracker.identity.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import java.util.List;

/**
 * 開示範囲。荷受人に示してよい追跡の項目の範囲（US-19 AC2、US-10。BR-07。W14 の Bolt 91）。到着予定・現在状態・主要実績・最終更新時刻の
 * 4 つだけで、料金・契約条件・書類・ほかの予約は含まない。招待の画面・メール・受諾の結果の画面が同じ範囲を示し、荷受人の問い合わせ（C-11。
 * Bolt 93）も同じ値を使う。
 *
 * @param items 示す項目の名前（画面の表記）
 */
@ValueObject
public record DisclosureScope(List<String> items) {

    /** 荷受人に示す標準の開示範囲（BR-07）。 */
    public static final DisclosureScope STANDARD = new DisclosureScope(List.of("到着予定", "現在状態", "主要実績", "最終更新時刻"));

    public DisclosureScope {
        items = List.copyOf(items);
    }
}

package com.example.cargotracker.ui.sharding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 画面の層のシナリオの組（Bolt 72）。CI は組ごとに別のランナー（別のアプリケーションと DB）で順に動かす。分ける単位は Feature ファイルで、
 * シナリオの多いファイルから順に、そのときいちばん少ない組へ割り振る。割り振りはファイル名と重みだけで決まる。
 *
 * @param index 組の番号（1 から）
 * @param total 組の数
 */
public record UiShard(int index, int total) {

    private static final Pattern SPEC = Pattern.compile("(\\d{1,2})/(\\d{1,2})");

    public UiShard {
        if (total < 1 || index < 1 || index > total) {
            throw new IllegalArgumentException("組の指定が範囲の外: " + index + "/" + total);
        }
    }

    /**
     * {@code 1/2} の形の指定を読む。読めない指定は例外にする（黙って全部を飛ばしたり、全部を動かしたりしない）。
     */
    public static UiShard parse(String text) {
        Matcher matcher = SPEC.matcher(text);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("組の指定は 1/2 の形: " + text);
        }
        return new UiShard(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
    }

    /** Feature ファイル名ごとの組の番号。 */
    public static Map<String, Integer> allocate(Map<String, Integer> weights, int total) {
        List<Map.Entry<String, Integer>> ordered = new ArrayList<>(weights.entrySet());
        ordered.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry::getKey));
        int[] loads = new int[total];
        Map<String, Integer> shards = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> feature : ordered) {
            int lightest = Arrays.stream(loads).min().orElseThrow();
            int target = 0;
            while (loads[target] != lightest) {
                target++;
            }
            loads[target] += feature.getValue();
            shards.put(feature.getKey(), target + 1);
        }
        return Collections.unmodifiableMap(shards);
    }

    /** この組で動かす Feature か。割り振りにないファイルは例外にする（どの組でも動かないシナリオを作らない）。 */
    public boolean includes(String featureName, Map<String, Integer> weights) {
        Integer assigned = allocate(weights, total).get(featureName);
        if (assigned == null) {
            throw new IllegalArgumentException("割り振りにない Feature: " + featureName);
        }
        return assigned == index;
    }
}

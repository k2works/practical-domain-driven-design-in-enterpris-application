package com.example.cargotracker.ui.sharding;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 画面の層の Feature ファイルごとの重み（シナリオとシナリオアウトラインの数。Bolt 72）。重みは組の大きさをそろえる目安で、数え違っても
 * どの組にも入らないファイルは出ない。
 */
public final class UiFeatureWeights {

    private static final Pattern SCENARIO = Pattern.compile("\\s*(シナリオ|シナリオアウトライン)\\s*:.*");

    private UiFeatureWeights() {}

    public static Map<String, Integer> read(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            Map<String, Integer> weights = new TreeMap<>();
            files.filter(file -> file.toString().endsWith(".feature"))
                    .forEach(file -> weights.put(file.getFileName().toString(), scenarios(file)));
            return weights;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int scenarios(Path file) {
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            return (int) lines.filter(line -> SCENARIO.matcher(line).matches()).count();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

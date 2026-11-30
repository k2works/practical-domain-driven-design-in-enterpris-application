package com.example.cargotracker.ui.sharding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 画面の層のシナリオの組分け（CI で並べて動かす。Bolt 72 の CP-72-2・CP-72-3）。漏れと重なりを check で見つける。 */
class UiShardTest {

    private static final Path FEATURES = Path.of(
                    System.getProperty("cargotracker.features", "src/test/resources/features"))
            .resolve("ui");

    private static List<String> featureFiles() throws IOException {
        try (Stream<Path> files = Files.list(FEATURES)) {
            return files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".feature"))
                    .sorted()
                    .toList();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void すべての画面のFeatureはちょうど一つの組に入る(int total) throws IOException {
        Map<String, Integer> weights = UiFeatureWeights.read(FEATURES);
        assertThat(weights.keySet()).containsExactlyInAnyOrderElementsOf(featureFiles());

        List<String> assigned = new ArrayList<>();
        IntStream.rangeClosed(1, total).forEach(index -> {
            UiShard shard = new UiShard(index, total);
            List<String> mine = weights.keySet().stream()
                    .filter(name -> shard.includes(name, weights))
                    .toList();
            assertThat(mine).as("組 %d/%d は空でない", index, total).isNotEmpty();
            assigned.addAll(mine);
        });

        assertThat(assigned).containsExactlyInAnyOrderElementsOf(featureFiles());
    }

    @Test
    void 組のシナリオの数の差は一番大きいFeatureの数を超えない() throws IOException {
        Map<String, Integer> weights = UiFeatureWeights.read(FEATURES);
        List<Integer> totals = IntStream.rangeClosed(1, 2)
                .mapToObj(index -> weights.entrySet().stream()
                        .filter(entry -> new UiShard(index, 2).includes(entry.getKey(), weights))
                        .mapToInt(Map.Entry::getValue)
                        .sum())
                .toList();

        int largest =
                weights.values().stream().mapToInt(Integer::intValue).max().orElseThrow();
        assertThat(Math.abs(totals.get(0) - totals.get(1))).isLessThanOrEqualTo(largest);
    }

    @Test
    void 割り振りは読んだ順によらず同じになる() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        weights.put("c.feature", 3);
        weights.put("a.feature", 3);
        weights.put("b.feature", 1);
        Map<String, Integer> reversed = new LinkedHashMap<>();
        reversed.put("b.feature", 1);
        reversed.put("a.feature", 3);
        reversed.put("c.feature", 3);

        assertThat(UiShard.allocate(weights, 2)).isEqualTo(UiShard.allocate(reversed, 2));
        assertThat(UiShard.allocate(weights, 2))
                .containsEntry("a.feature", 1)
                .containsEntry("c.feature", 2)
                .containsEntry("b.feature", 1);
    }

    @Test
    void Featureの重みはシナリオとシナリオアウトラインの数で撮影用は数えない() throws IOException {
        Map<String, Integer> weights = UiFeatureWeights.read(FEATURES);

        assertThat(weights.get("audit_trail_ui.feature")).isEqualTo(2);
        assertThat(weights).containsKey("manual_screenshots.feature");
    }

    @ParameterizedTest
    @CsvSource({"1/2, 1, 2", "2/2, 2, 2", "3/3, 3, 3"})
    void 組の指定は番号と全体の数で読む(String text, int index, int total) {
        assertThat(UiShard.parse(text)).isEqualTo(new UiShard(index, total));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2", "0/2", "3/2", "1/0", "a/2", "1/2/3"})
    void 読めない組の指定は全部を飛ばさず失敗にする(String text) {
        assertThatIllegalArgumentException().isThrownBy(() -> UiShard.parse(text));
    }

    @ParameterizedTest
    @CsvSource({
        "classpath:features/ui/audit_trail_ui.feature, audit_trail_ui.feature",
        "features/ui/audit_trail_ui.feature, audit_trail_ui.feature"
    })
    void 画面のFeatureの場所からファイル名を取り出す(String resource, String name) {
        assertThat(UiShardFilter.uiFeatureName(resource)).contains(name);
    }

    @ParameterizedTest
    @ValueSource(strings = {"features/booking/request_amendment.feature", "com/example/SomeTest.class"})
    void 画面のFeatureでないものは組分けの対象にしない(String resource) {
        assertThat(UiShardFilter.uiFeatureName(resource)).isEmpty();
    }
}

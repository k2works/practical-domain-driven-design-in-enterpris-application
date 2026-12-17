package com.example.cargotracker.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 移行の版の重複を CI で止める（W12 の C-6。Bolt 86）。Flyway は読み込む場所の組の中に同じ版があると検証で全部を落とす（Bolt 81 で、
 * 手で付けた切りのよい時刻が同じ日の Bolt 同士で衝突した）。読み込む場所は {@code application.properties} のとおり、{@code common} と
 * 実行する DB の {@code h2}／{@code postgresql}（開発は {@code dev-data} も足す）。{@code h2} と {@code postgresql} の同じ版は
 * 同時に読まないので許す。新しい移行を足す前に {@code ls} で版を確かめる（決まり）。この検査が、守られなかったときに止める。
 */
class FlywayMigrationVersionTest {

    private static final Path DB = Path.of("src/main/resources/db");
    private static final Pattern VERSIONED = Pattern.compile("^V(\\d+)__.+\\.sql$");

    /** 読み込む場所の組ごとに、版の重複を探す（{@code 版 -> 重複したファイル}）。 */
    static Map<String, List<String>> duplicatesIn(List<Path> locations) throws IOException {
        Map<String, List<String>> byVersion = new TreeMap<>();
        for (Path location : locations) {
            if (!Files.isDirectory(location)) {
                continue;
            }
            try (Stream<Path> files = Files.list(location)) {
                for (Path file : files.toList()) {
                    Matcher matcher = VERSIONED.matcher(file.getFileName().toString());
                    if (matcher.matches()) {
                        byVersion
                                .computeIfAbsent(matcher.group(1), version -> new ArrayList<>())
                                .add(DB.relativize(file).toString().replace('\\', '/'));
                    }
                }
            }
        }
        byVersion.values().removeIf(files -> files.size() < 2);
        return byVersion;
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"h2", "postgresql"})
    void 読み込む場所の組の中で移行の版は重複しない(String vendor) throws IOException {
        List<Path> locations =
                List.of(DB.resolve("migration/common"), DB.resolve("migration/" + vendor), DB.resolve("dev-data"));

        assertThat(duplicatesIn(locations)).as("同じ版の移行（足す前に ls で版を確かめる）").isEmpty();
    }

    @Test
    void h2とpostgresqlの同じ版は別々に読むので重複とは数えない() throws IOException {
        Map<String, List<String>> both =
                duplicatesIn(List.of(DB.resolve("migration/h2"), DB.resolve("migration/postgresql")));

        // 同時に読まない組を 1 つにまとめると重複に見える。検査が組ごとに見ていることの確かめ
        assertThat(both).isNotEmpty();
        assertThat(duplicatesIn(List.of(DB.resolve("migration/h2")))).isEmpty();
        assertThat(duplicatesIn(List.of(DB.resolve("migration/postgresql")))).isEmpty();
    }
}

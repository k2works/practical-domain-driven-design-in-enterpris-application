package com.example.cargotracker.ui.sharding;

import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.platform.engine.FilterResult;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.support.descriptor.ClasspathResourceSource;
import org.junit.platform.launcher.PostDiscoveryFilter;

/**
 * システムプロパティ {@code cargotracker.ui.shard}（{@code 1/2} の形）があるとき、その組の画面の層の Feature だけを残す（Bolt 72）。指定が
 * なければ何も除かない（手元の {@code uiTest}、動画の撮影、ほかのテストのタスク）。画面の Feature でないものは除かない。JUnit Platform が
 * {@code META-INF/services} から読み込む。
 */
public class UiShardFilter implements PostDiscoveryFilter {

    static final String PROPERTY = "cargotracker.ui.shard";

    private static final Pattern UI_FEATURE = Pattern.compile("(?:classpath:)?features/ui/([^/]+\\.feature)");

    private final Optional<UiShard> shard =
            Optional.ofNullable(System.getProperty(PROPERTY)).map(UiShard::parse);
    private Map<String, Integer> weights;

    @Override
    public FilterResult apply(TestDescriptor descriptor) {
        if (shard.isEmpty()) {
            return FilterResult.included("組の指定がない");
        }
        Optional<String> feature = descriptor
                .getSource()
                .filter(ClasspathResourceSource.class::isInstance)
                .map(ClasspathResourceSource.class::cast)
                .flatMap(source -> uiFeatureName(source.getClasspathResourceName()));
        return FilterResult.includedIf(feature.isEmpty() || shard.get().includes(feature.get(), weights()));
    }

    /** クラスパスの場所が画面の Feature なら、そのファイル名。 */
    static Optional<String> uiFeatureName(String resource) {
        Matcher matcher = UI_FEATURE.matcher(resource);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private Map<String, Integer> weights() {
        if (weights == null) {
            URL directory = Objects.requireNonNull(
                    UiShardFilter.class.getClassLoader().getResource("features/ui"), "features/ui");
            try {
                weights = UiFeatureWeights.read(Path.of(directory.toURI()));
            } catch (URISyntaxException e) {
                throw new IllegalStateException(e);
            }
        }
        return weights;
    }
}

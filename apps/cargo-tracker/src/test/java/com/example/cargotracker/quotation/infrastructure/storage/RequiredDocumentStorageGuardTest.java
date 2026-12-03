package com.example.cargotracker.quotation.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * 書類の保存の守り（ADR-022、Bolt 60 の CP-60-4）。ステージング・本番では S3 に固定し、ローカルの実装（検査の状態を設定で決める）を使わせない。
 */
class RequiredDocumentStorageGuardTest {

    private static MockEnvironment environment(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    @Test
    void ステージングと本番はS3を使いバケットの設定が要る() {
        for (String profile : new String[] {"staging", "prod"}) {
            MockEnvironment environment = environment(profile);
            environment.setProperty(RequiredDocumentStorageGuard.BUCKET_PROPERTY, "cargo-tracker-required-documents");

            assertThat(RequiredDocumentStorageGuard.usesS3(environment)).isTrue();
            RequiredDocumentStorageGuard.check(environment);
        }
    }

    @Test
    void ステージングと本番でバケットの設定がなければ起動を止める() {
        for (String profile : new String[] {"staging", "prod"}) {
            var environment = environment(profile);
            assertThatThrownBy(() -> RequiredDocumentStorageGuard.check(environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(RequiredDocumentStorageGuard.BUCKET_PROPERTY);
        }
    }

    @Test
    void ステージングと本番で検査の状態を設定で決める指定があれば起動を止める() {
        MockEnvironment environment = environment("prod");
        environment.setProperty(RequiredDocumentStorageGuard.BUCKET_PROPERTY, "bucket");
        environment.setProperty(RequiredDocumentStorageGuard.SCAN_STATUS_PROPERTY, "CLEAN");

        assertThatThrownBy(() -> RequiredDocumentStorageGuard.check(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(RequiredDocumentStorageGuard.SCAN_STATUS_PROPERTY);
    }

    @Test
    void 開発とテストはローカルを使いバケットの設定を求めない() {
        for (MockEnvironment environment : new MockEnvironment[] {environment(), environment("dev")}) {
            assertThat(RequiredDocumentStorageGuard.usesS3(environment)).isFalse();
            RequiredDocumentStorageGuard.check(environment);
        }
    }

    @Test
    void 本番の既定のproductionのプロファイルでもS3を使いバケットの設定が要る() {
        MockEnvironment production = environment("production");
        assertThat(RequiredDocumentStorageGuard.usesS3(production)).isTrue();
        assertThatThrownBy(() -> RequiredDocumentStorageGuard.check(production))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(RequiredDocumentStorageGuard.BUCKET_PROPERTY);
    }

    @Test
    void 環境の名前だけがproductionやstagingでもS3を使いバケットの設定が要る() {
        for (String deployment : new String[] {"production", "staging"}) {
            MockEnvironment environment = environment();
            environment.setProperty("cargotracker.deployment.environment", deployment);
            assertThat(RequiredDocumentStorageGuard.usesS3(environment))
                    .as(deployment)
                    .isTrue();
            assertThatThrownBy(() -> RequiredDocumentStorageGuard.check(environment))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}

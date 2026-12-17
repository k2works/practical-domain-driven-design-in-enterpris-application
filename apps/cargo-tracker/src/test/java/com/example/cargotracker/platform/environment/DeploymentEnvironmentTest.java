package com.example.cargotracker.platform.environment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * ステージング・本番かの判定（ADR-027、Bolt 82 の H-1）。Terraform の既定値（本番の {@code spring_profile=production}、
 * {@code deployment_environment=production}、ステージングの {@code staging}）と、守りが見る名前を突き合わせる（決まり 4）。
 */
class DeploymentEnvironmentTest {

    private static MockEnvironment environment(String deployment, String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        if (deployment != null) {
            environment.setProperty(DeploymentEnvironment.DEPLOYMENT_PROPERTY, deployment);
        }
        return environment;
    }

    private static boolean judge(MockEnvironment environment) {
        return DeploymentEnvironment.isStagingOrProduction(
                environment.getActiveProfiles(), environment.getProperty(DeploymentEnvironment.DEPLOYMENT_PROPERTY));
    }

    @Test
    void プロファイルがstagingとprodとproductionならステージング本番とみなす() {
        for (String profile : new String[] {"staging", "prod", "production"}) {
            assertThat(judge(environment(null, profile))).as(profile).isTrue();
        }
    }

    @Test
    void 環境の名前がstagingとproductionならプロファイルによらずみなす() {
        for (String deployment : new String[] {"staging", "production"}) {
            assertThat(judge(environment(deployment))).as(deployment).isTrue();
            assertThat(judge(environment(deployment, "dev")))
                    .as(deployment + " と dev")
                    .isTrue();
        }
    }

    @Test
    void devとproductionを併用したときはみなす() {
        assertThat(judge(environment(null, "dev", "production"))).isTrue();
    }

    @Test
    void 開発とテストとデモとプロファイルなしと環境の名前なしはみなさない() {
        assertThat(judge(environment(null))).isFalse();
        assertThat(judge(environment(null, "dev"))).isFalse();
        assertThat(judge(environment(null, "test"))).isFalse();
        assertThat(judge(environment("demo", "dev"))).isFalse();
        assertThat(judge(environment("local"))).isFalse();
        assertThat(judge(environment(" ", "dev"))).isFalse();
    }
}

package com.example.cargotracker.platform.environment;

import java.util.Set;

/**
 * ステージング・本番かの判定（ADR-027。Bolt 82 の H-1）。起動時の守り（書類の保存・メール・公開の URL・dev だけの設定）が共通に使い、
 * 環境の名前の食い違いで守りが外れないようにする。Terraform の既定値は、本番がプロファイル {@code production}・環境の名前
 * {@code production}、ステージングが {@code staging}・{@code staging}（旧来の {@code prod} も受ける）。
 *
 * <p>プロファイルが {@link #PROFILES} のどれか、<strong>または</strong>環境の名前が {@link #DEPLOYMENTS} のどれかなら、
 * ステージング・本番とみなす。どちらかが当たれば当てはまる（安全側に倒す）。dev と併用していてもみなす。
 * Spring の型に依存しないよう、入力は素の値（有効なプロファイルと環境の名前）にする。
 */
public final class DeploymentEnvironment {

    /** 環境の名前のプロパティ（Terraform がタスクの環境変数 {@code CARGOTRACKER_DEPLOYMENT_ENVIRONMENT} で渡す）。 */
    public static final String DEPLOYMENT_PROPERTY = "cargotracker.deployment.environment";

    /** ステージング・本番とみなすプロファイル。 */
    static final Set<String> PROFILES = Set.of("staging", "prod", "production");

    /** ステージング・本番とみなす環境の名前。 */
    static final Set<String> DEPLOYMENTS = Set.of("staging", "production");

    private DeploymentEnvironment() {}

    /**
     * ステージング・本番か。
     *
     * @param activeProfiles 有効なプロファイル
     * @param deployment 環境の名前（なければ null か空）
     */
    public static boolean isStagingOrProduction(String[] activeProfiles, String deployment) {
        for (String profile : activeProfiles) {
            if (PROFILES.contains(profile)) {
                return true;
            }
        }
        return deployment != null && DEPLOYMENTS.contains(deployment.strip());
    }
}

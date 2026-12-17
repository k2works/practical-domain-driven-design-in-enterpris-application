package com.example.cargotracker.quotation.infrastructure.storage;

import com.example.cargotracker.platform.environment.DeploymentEnvironment;
import org.springframework.core.env.Environment;

/**
 * 書類の保存の守り（ADR-022、Bolt 60 の CP-60-4）。ステージング・本番は S3 に固定し、バケットの設定がなければ起動を止める。
 * ローカルの実装は検査の状態を設定で決められる（既定は検査済み）ので、ステージング・本番で使うと検査を素通りできる。
 * そのため、ステージング・本番でローカルの実装を選べないようにし、検査の状態を設定で決める指定もあれば起動を止める。
 */
public final class RequiredDocumentStorageGuard {

    /** S3 のバケット名の設定（{@code cargotracker.document-storage.s3.bucket}。ステージング・本番は Terraform が環境変数で渡す）。 */
    static final String BUCKET_PROPERTY = "cargotracker.document-storage.s3.bucket";

    /** 開発の検査の状態の設定（{@code cargotracker.document-storage.scan-status}）。 */
    static final String SCAN_STATUS_PROPERTY = "cargotracker.document-storage.scan-status";

    private RequiredDocumentStorageGuard() {}

    /** S3 を使うか（ステージング・本番）。それ以外（開発・テスト）はローカル。 */
    public static boolean usesS3(Environment environment) {
        return DeploymentEnvironment.isStagingOrProduction(
                environment.getActiveProfiles(), environment.getProperty(DeploymentEnvironment.DEPLOYMENT_PROPERTY));
    }

    /**
     * 環境と書類の保存の設定の組が正しいかを確かめる。
     *
     * @throws IllegalStateException ステージング・本番に S3 のバケットの設定がない、または検査の状態を設定で決める指定があるとき
     */
    public static void check(Environment environment) {
        if (!usesS3(environment)) {
            return;
        }
        String bucket = environment.getProperty(BUCKET_PROPERTY);
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("ステージング・本番では必要書類の S3 のバケットの設定（" + BUCKET_PROPERTY + "）が要る");
        }
        if (environment.containsProperty(SCAN_STATUS_PROPERTY)) {
            throw new IllegalStateException("ステージング・本番では書類の検査の状態を設定で決められない（" + SCAN_STATUS_PROPERTY + " を外す）");
        }
    }
}

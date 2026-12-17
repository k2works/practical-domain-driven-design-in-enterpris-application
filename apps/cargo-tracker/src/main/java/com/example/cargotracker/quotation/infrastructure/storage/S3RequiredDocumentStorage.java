package com.example.cargotracker.quotation.infrastructure.storage;

import com.example.cargotracker.quotation.domain.model.aggregates.RequiredDocumentStorage;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentScanStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectTaggingRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.Tag;

/**
 * 書類の保存の S3 の実装（ステージング・本番。ADR-008、ADR-022）。オブジェクトキーはファイル名を使わず
 * {@code quotation/{輸送要求 ID}/{UUID}} にし、形の違うキーは読まない。
 *
 * <p>検査は GuardDuty のマルウェア保護（S3）が非同期に行い、結果をオブジェクトのタグ {@value #SCAN_STATUS_TAG} に付ける。
 * このクラスはタグを読むだけで、検査の結果のタグがまだないオブジェクトは検査中として返す。値は {@code NO_THREATS_FOUND}（検査済み）、
 * {@code THREATS_FOUND}（拒否）、それ以外（{@code UNSUPPORTED}・{@code ACCESS_DENIED}・{@code FAILED}・未知の値）は検査できないとして、
 * 開けない側に倒す。実環境（AWS）がない開発では確かめられないので、実環境での確認は人が行う（Bolt 60 の CP-60-5）。
 */
public final class S3RequiredDocumentStorage implements RequiredDocumentStorage {

    /** GuardDuty が検査の結果を付けるタグのキー。 */
    static final String SCAN_STATUS_TAG = "GuardDutyMalwareScanStatus";

    private static final String UUID_TEXT = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final Pattern OBJECT_KEY = Pattern.compile("quotation/" + UUID_TEXT + "/" + UUID_TEXT);

    private final S3Client s3;
    private final String bucket;

    public S3RequiredDocumentStorage(S3Client s3, String bucket) {
        this.s3 = Objects.requireNonNull(s3, "s3");
        this.bucket = Objects.requireNonNull(bucket, "bucket");
    }

    @Override
    public String store(TransportRequestId transportRequestId, byte[] content) {
        String objectKey = "quotation/" + transportRequestId.value() + "/" + UUID.randomUUID();
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(objectKey).build(), RequestBody.fromBytes(content));
        return objectKey;
    }

    @Override
    public byte[] read(String objectKey) {
        requireObjectKey(objectKey);
        return s3.getObjectAsBytes(
                        GetObjectRequest.builder().bucket(bucket).key(objectKey).build())
                .asByteArray();
    }

    @Override
    public DocumentScanStatus scanStatus(String objectKey) {
        requireObjectKey(objectKey);
        return s3
                .getObjectTagging(GetObjectTaggingRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .build())
                .tagSet()
                .stream()
                .filter(tag -> SCAN_STATUS_TAG.equals(tag.key()))
                .map(Tag::value)
                .findFirst()
                .map(S3RequiredDocumentStorage::fromTag)
                .orElse(DocumentScanStatus.PENDING);
    }

    private static DocumentScanStatus fromTag(String value) {
        return switch (value) {
            case "NO_THREATS_FOUND" -> DocumentScanStatus.CLEAN;
            case "THREATS_FOUND" -> DocumentScanStatus.INFECTED;
            default -> DocumentScanStatus.UNSCANNABLE;
        };
    }

    private static void requireObjectKey(String objectKey) {
        if (!OBJECT_KEY.matcher(objectKey).matches()) {
            throw new IllegalArgumentException("書類のオブジェクトキーの形が違う: " + objectKey);
        }
    }
}

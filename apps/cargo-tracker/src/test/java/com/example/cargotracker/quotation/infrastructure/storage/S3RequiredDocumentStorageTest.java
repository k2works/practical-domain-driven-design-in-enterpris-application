package com.example.cargotracker.quotation.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentScanStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectTaggingRequest;
import software.amazon.awssdk.services.s3.model.GetObjectTaggingResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.Tag;

/**
 * S3 の書類の保存（本番。ADR-008、ADR-022）。実環境の S3 と GuardDuty がないので、S3 のクライアントを置き換えて、
 * 保存・読み取りの要求と、検査の結果のタグ（{@code GuardDutyMalwareScanStatus}）の読み方を確かめる。実環境での確認は人が行う（Bolt 60 の CP-60-5）。
 */
class S3RequiredDocumentStorageTest {

    private static final String BUCKET = "cargo-tracker-required-documents";
    private static final String UUID_TEXT = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final S3Client s3 = mock(S3Client.class);
    private final S3RequiredDocumentStorage storage = new S3RequiredDocumentStorage(s3, BUCKET);
    private final TransportRequestId id = new TransportRequestId(UUID.randomUUID());

    @Test
    void 保存するとファイル名を使わないキーでバケットに置く() {
        byte[] content = {1, 2, 3};

        String objectKey = storage.store(id, content);

        assertThat(objectKey).matches("quotation/" + id.value() + "/" + UUID_TEXT);
        ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3).putObject(request.capture(), any(RequestBody.class));
        assertThat(request.getValue().bucket()).isEqualTo(BUCKET);
        assertThat(request.getValue().key()).isEqualTo(objectKey);
    }

    @Test
    void 読み取りはバケットとキーで中身を返す() {
        String objectKey = "quotation/" + id.value() + "/" + UUID.randomUUID();
        byte[] content = {9, 8, 7};
        given(s3.getObjectAsBytes(any(GetObjectRequest.class)))
                .willReturn(
                        ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), content));

        assertThat(storage.read(objectKey)).isEqualTo(content);

        ArgumentCaptor<GetObjectRequest> request = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(s3).getObjectAsBytes(request.capture());
        assertThat(request.getValue().bucket()).isEqualTo(BUCKET);
        assertThat(request.getValue().key()).isEqualTo(objectKey);
    }

    @Test
    void 形の違うキーは読まない() {
        assertThatThrownBy(() -> storage.read("quotation/../secret")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.scanStatus("other/key")).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "NO_THREATS_FOUND, CLEAN",
        "THREATS_FOUND, INFECTED",
        "UNSUPPORTED, UNSCANNABLE",
        "ACCESS_DENIED, UNSCANNABLE",
        "FAILED, UNSCANNABLE",
        "SOMETHING_NEW, UNSCANNABLE"
    })
    void 検査の結果のタグを状態にする(String tagValue, DocumentScanStatus expected) {
        givenTags(List.of(Tag.builder().key("owner").value("x").build(), scanTag(tagValue)));

        assertThat(storage.scanStatus("quotation/" + id.value() + "/" + UUID.randomUUID()))
                .isEqualTo(expected);
    }

    @Test
    void 結果のタグがなければ検査中にする() {
        givenTags(List.of());
        assertThat(storage.scanStatus("quotation/" + id.value() + "/" + UUID.randomUUID()))
                .isEqualTo(DocumentScanStatus.PENDING);

        givenTags(List.of(Tag.builder().key("owner").value("x").build()));
        assertThat(storage.scanStatus("quotation/" + id.value() + "/" + UUID.randomUUID()))
                .isEqualTo(DocumentScanStatus.PENDING);
    }

    private void givenTags(List<Tag> tags) {
        given(s3.getObjectTagging(any(GetObjectTaggingRequest.class)))
                .willReturn(GetObjectTaggingResponse.builder().tagSet(tags).build());
    }

    private static Tag scanTag(String value) {
        return Tag.builder().key("GuardDutyMalwareScanStatus").value(value).build();
    }
}

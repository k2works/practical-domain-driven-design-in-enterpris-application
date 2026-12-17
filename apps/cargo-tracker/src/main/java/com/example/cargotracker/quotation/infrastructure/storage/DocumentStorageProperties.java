package com.example.cargotracker.quotation.infrastructure.storage;

import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentScanStatus;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 書類の保存先の設定（{@code cargotracker.document-storage.base-dir}）。指定がなければ一時ディレクトリの下に置く。
 *
 * @param baseDir 保存先のディレクトリ
 * @param scanStatus 開発環境の書類の検査の状態（{@code cargotracker.document-storage.scan-status}。既定は検査済み。ADR-022）
 */
@ConfigurationProperties("cargotracker.document-storage")
public record DocumentStorageProperties(Path baseDir, DocumentScanStatus scanStatus) {

    public DocumentStorageProperties {
        if (baseDir == null) {
            baseDir = Path.of(System.getProperty("java.io.tmpdir"), "cargo-tracker", "documents");
        }
        if (scanStatus == null) {
            scanStatus = DocumentScanStatus.CLEAN;
        }
    }
}

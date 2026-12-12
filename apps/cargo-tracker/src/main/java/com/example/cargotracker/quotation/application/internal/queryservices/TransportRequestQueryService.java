package com.example.cargotracker.quotation.application.internal.queryservices;

import com.example.cargotracker.quotation.domain.model.aggregates.RequiredDocumentStorage;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequestRepository;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentScanStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestSummary;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 荷主が自社の輸送要求を照会する入力ポート（C-02・C-04）。照会は必ず荷主企業で絞る（Q-INV-08）。
 * 社内の営業担当者の照会は {@link StaffTransportRequestQueryService} を使う。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code QuotationConfiguration} が担う。
 */
@Service
public class TransportRequestQueryService {

    /** 見積依頼の一覧の 1 ページの件数。 */
    public static final int PAGE_SIZE = 50;

    private final TransportRequestRepository repository;
    private final RequiredDocumentStorage documentStorage;

    public TransportRequestQueryService(
            TransportRequestRepository repository, RequiredDocumentStorage documentStorage) {
        this.repository = repository;
        this.documentStorage = documentStorage;
    }

    /** 荷主企業の輸送要求を業務番号で照会する（画面には内部の ID でなく業務番号を出す。D-4）。他社の輸送要求は見つからない。 */
    @Transactional(readOnly = true)
    public Optional<TransportRequest> findByNumber(TransportRequestNumber number, CompanyId shipperCompanyId) {
        return repository.findByNumber(number, shipperCompanyId);
    }

    /**
     * 荷主企業の輸送要求を、最初の提出時刻の新しい順に 1 ページ分（{@link #PAGE_SIZE} 件）一覧する（見積依頼の一覧）。範囲外の頁
     * （0 以下、頁の数より大きい）は端の頁に丸める。全件を描画すると SCL-04 の量で p95 14.8 秒になった（#57）。
     */
    @Transactional(readOnly = true)
    public TransportRequestPage findPage(CompanyId shipperCompanyId, int requestedPage) {
        int total = repository.countByShipper(shipperCompanyId);
        int pageCount = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(Math.max(requestedPage, 1), pageCount);
        List<TransportRequestSummary> items =
                repository.findSummariesByShipper(shipperCompanyId, (page - 1) * PAGE_SIZE, PAGE_SIZE);
        return new TransportRequestPage(items, page, pageCount, total);
    }

    /**
     * 荷主企業の輸送要求の必要書類を取得する（D-20: 提出した荷主は開ける）。他社の輸送要求の書類は見つからない（Q-INV-08）。
     */
    @Transactional(readOnly = true)
    public Optional<DocumentOpening> findDocument(
            TransportRequestNumber number, CompanyId shipperCompanyId, int versionNo, int documentNo) {
        return repository
                .findByNumber(number, shipperCompanyId)
                .flatMap(request -> request.document(versionNo, documentNo))
                .map(document -> DocumentOpenings.open(documentStorage, document));
    }

    /** 輸送要求の現在の版の書類の検査の状態（書類番号ごと。ADR-022）。 */
    @Transactional(readOnly = true)
    public Map<Integer, DocumentScanStatus> scanStatuses(TransportRequest request) {
        return DocumentOpenings.scanStatuses(documentStorage, request);
    }
}

package com.example.cargotracker.quotation.application.internal.queryservices;

import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.QuotationRepository;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequestRepository;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipperLatestQuotationSummary;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 荷主が自社の見積依頼の見積りを照会する入力ポート（C-04。US-03 AC2）。照会は必ず荷主企業で絞る（Q-INV-08）。
 * 荷主に見せるのは提示した見積り（提示済みと、提示した後に置換済み・失効になったもの）だけで、社内承認の前の見積りは見せない。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code QuotationConfiguration} が担う。
 */
@Service
public class QuotationQueryService {

    private final TransportRequestRepository transportRequestRepository;
    private final QuotationRepository quotationRepository;

    public QuotationQueryService(
            TransportRequestRepository transportRequestRepository, QuotationRepository quotationRepository) {
        this.transportRequestRepository = transportRequestRepository;
        this.quotationRepository = quotationRepository;
    }

    /**
     * 荷主企業の見積依頼の、提示した見積りを見積り番号の新しい順に返す（C-04。最新と読み取り専用の旧版。US-03 AC5。Bolt 11）。
     * 提示する前に置き換えた見積りと、承認待ちの見積りは含めない。他社の見積依頼の見積りは見つからない。
     */
    @Transactional(readOnly = true)
    public List<Quotation> findVisible(TransportRequestNumber number, CompanyId shipperCompanyId) {
        return transportRequestRepository
                .findByNumber(number, shipperCompanyId)
                .map(request -> quotationRepository.findByTransportRequestId(request.id()).stream()
                        .filter(Quotation::isVisibleToShipper)
                        .sorted(Comparator.comparingInt(Quotation::quotationNo).reversed())
                        .toList())
                .orElse(List.of());
    }

    /**
     * 荷主企業の見積依頼の、いま荷主が承認できる見積りのうち見積り番号が最大のもの（予約の詳細 C-07 が承認の画面へ導くため。D-203。Bolt 121-2）。
     * 承認できるかは集約に問い合わせる（失効・置換済み・承認済みは除く）。
     */
    @Transactional(readOnly = true)
    public Optional<Quotation> findAwaitingApproval(
            TransportRequestNumber number, CompanyId shipperCompanyId, UtcInstant now) {
        return findVisible(number, shipperCompanyId).stream()
                .filter(quotation -> quotation.approvalRejectionAt(now).isEmpty())
                .findFirst();
    }

    /**
     * 荷主企業の見積依頼ごとの、荷主に見える最新の見積り（荷主の見積依頼の一覧 C-02 の状態の選び方。D-85。Bolt 35d）。他社の見積依頼は
     * 含めない。
     */
    @Transactional(readOnly = true)
    public List<ShipperLatestQuotationSummary> findLatestVisibleSummaries(
            CompanyId shipperCompanyId, Collection<TransportRequestNumber> numbers) {
        return quotationRepository.findLatestVisibleForShipper(shipperCompanyId, numbers);
    }
}

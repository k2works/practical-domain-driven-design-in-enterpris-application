package com.example.cargotracker.routing.application.internal.queryservices;

import com.example.cargotracker.routing.application.internal.outboundservices.acl.AmendmentRequestNote;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.BookingAmendmentRequests;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.entities.RouteVersion;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignReasonCode;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 再設計の画面と候補の比較に出す、荷主の申請の内容と理由（D-200。Bolt 122）。予約の変更による再設計の案件（再設計要の理由、または再設計の版が引き継いだ
 * 理由が「予約の変更」）だけ、予約の公開 API に問い合わせる。案件の担当範囲は、呼び手が案件を取るときに確かめている。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code RoutingConfiguration} が担う。
 */
@Service
public class RoutingAmendmentNoticeQueryService {

    private final BookingAmendmentRequests amendmentRequests;

    public RoutingAmendmentNoticeQueryService(BookingAmendmentRequests amendmentRequests) {
        this.amendmentRequests = amendmentRequests;
    }

    /** 案件の再設計が予約の変更によるとき、荷主の申請の内容と理由。ほかは空。 */
    @Transactional(readOnly = true)
    public Optional<AmendmentRequestNote> find(RoutingCase routingCase) {
        if (!byAmendment(routingCase.routeVersion())) {
            return Optional.empty();
        }
        return amendmentRequests.find(
                routingCase.transportRequestId(), routingCase.number().text());
    }

    private static boolean byAmendment(RouteVersion version) {
        return version.redesign()
                        .map(redesign -> redesign.reasons().contains(RedesignReasonCode.AMENDMENT_REQUESTED))
                        .orElse(false)
                || version.redesignOrigin()
                        .map(origin -> origin.condition().reasons().contains(RedesignReasonCode.AMENDMENT_REQUESTED))
                        .orElse(false);
    }
}

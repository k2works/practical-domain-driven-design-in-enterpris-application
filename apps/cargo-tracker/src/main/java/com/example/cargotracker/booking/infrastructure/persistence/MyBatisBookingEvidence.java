package com.example.cargotracker.booking.infrastructure.persistence;

import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.BusinessOperationEvidenceSource;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Repository;

/** 予約の重要操作の根拠（US-17 AC3）。 */
@Repository
public class MyBatisBookingEvidence implements BusinessOperationEvidenceSource {

    private final BookingEvidenceMapper mapper;

    public MyBatisBookingEvidence(BookingEvidenceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Set<BusinessOperation> operations() {
        return Set.of(
                BusinessOperation.BOOKING_CONFIRMED,
                BusinessOperation.BOOKING_CHANGE_REQUESTED,
                BusinessOperation.BOOKING_CANCELLATION_REQUESTED,
                BusinessOperation.BOOKING_CHANGE_APPROVED,
                BusinessOperation.BOOKING_CHANGE_REJECTED,
                BusinessOperation.BOOKING_CANCELLATION_APPROVED,
                BusinessOperation.BOOKING_CANCELLATION_REJECTED,
                BusinessOperation.BOOKING_AMENDMENT_CONFIRMED,
                BusinessOperation.BOOKING_AMENDMENT_CANCELLED);
    }

    @Override
    public List<BusinessOperationEvidence> find(UtcInstant from, UtcInstant until) {
        return mapper
                .selectEvidence(
                        from.instant().atOffset(ZoneOffset.UTC), until.instant().atOffset(ZoneOffset.UTC))
                .stream()
                .map(row -> new BusinessOperationEvidence(
                        BusinessOperation.valueOf(row.operation()),
                        row.targetId(),
                        row.targetVersion(),
                        new UtcInstant(row.occurredAt().toInstant())))
                .toList();
    }
}

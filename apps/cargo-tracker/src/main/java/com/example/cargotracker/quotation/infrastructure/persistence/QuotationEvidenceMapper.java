package com.example.cargotracker.quotation.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 重要操作の根拠の読み出し（US-17 AC3）。 */
@Mapper
public interface QuotationEvidenceMapper {

    List<QuotationEvidenceRow> selectEvidence(@Param("from") OffsetDateTime from, @Param("until") OffsetDateTime until);
}

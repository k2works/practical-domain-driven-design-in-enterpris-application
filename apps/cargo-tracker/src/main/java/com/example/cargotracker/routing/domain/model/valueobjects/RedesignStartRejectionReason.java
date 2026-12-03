package com.example.cargotracker.routing.domain.model.valueobjects;

/** 再設計の開始を拒否する理由（US-08 AC3。Bolt 83）。画面が理由ごとの文言を示す。 */
public enum RedesignStartRejectionReason {
    /** 経路設計者の役割を持たない（R-INV-04）。 */
    NOT_ROUTE_DESIGNER,
    /** 案件の最新の経路版が再設計要でない。 */
    NOT_REDESIGN_REQUIRED,
    /** すでに再設計を始めている（再設計の経路版が作成中か候補提示済み）。 */
    ALREADY_STARTED
}

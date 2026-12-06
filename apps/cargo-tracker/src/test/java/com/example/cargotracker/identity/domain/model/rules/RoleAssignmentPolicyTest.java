package com.example.cargotracker.identity.domain.model.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.identity.domain.model.valueobjects.CompanyKind;
import com.example.cargotracker.shared.domain.Role;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** 役割の割り当ての規則（Bolt 34。IA-INV-01 の職務分離と IA-INV-13 の企業の種類）。 */
class RoleAssignmentPolicyTest {

    private static final Set<Role> BUSINESS_ROLES = EnumSet.of(
            Role.SHIPPER,
            Role.SALES,
            Role.ROUTE_DESIGNER,
            Role.TRACKING_MANAGER,
            Role.DATA_STEWARD,
            Role.CUSTOMER_SUPPORT);

    @ParameterizedTest(name = "{0} とシステム管理者は競合する")
    @EnumSource(
            value = Role.class,
            names = {"SHIPPER", "SALES", "ROUTE_DESIGNER", "TRACKING_MANAGER", "DATA_STEWARD", "CUSTOMER_SUPPORT"})
    void システム管理者と業務の役割は競合する(Role business) {
        assertThat(RoleAssignmentPolicy.conflicts(Set.of(Role.SYSTEM_ADMIN, business)))
                .containsExactlyInAnyOrder(Role.SYSTEM_ADMIN, business);
    }

    @ParameterizedTest(name = "{0} と監査担当者は競合する")
    @EnumSource(
            value = Role.class,
            names = {"SHIPPER", "SALES", "ROUTE_DESIGNER", "TRACKING_MANAGER", "DATA_STEWARD", "CUSTOMER_SUPPORT"})
    void 監査担当者と業務の役割は競合する(Role business) {
        assertThat(RoleAssignmentPolicy.conflicts(Set.of(Role.AUDITOR, business)))
                .containsExactlyInAnyOrder(Role.AUDITOR, business);
    }

    @Test
    void システム管理者と監査担当者の併用は競合しない() {
        // BR-15 が禁じるのは業務データを変更できる役割との併用だけ（Bolt 34 の確認ポイント 6）
        assertThat(RoleAssignmentPolicy.conflicts(Set.of(Role.SYSTEM_ADMIN, Role.AUDITOR)))
                .isEmpty();
    }

    @Test
    void 業務の役割どうしは競合しない() {
        assertThat(RoleAssignmentPolicy.conflicts(BUSINESS_ROLES)).isEmpty();
    }

    @Test
    void 競合する役割をすべて示す() {
        assertThat(RoleAssignmentPolicy.conflicts(
                        Set.of(Role.SYSTEM_ADMIN, Role.AUDITOR, Role.SALES, Role.ROUTE_DESIGNER)))
                .containsExactlyInAnyOrder(Role.SYSTEM_ADMIN, Role.AUDITOR, Role.SALES, Role.ROUTE_DESIGNER);
    }

    @Test
    void 監督の役割を足すか外す変更はその役割を示す() {
        // 監督の役割（システム管理者・監査担当者）は画面で付け外ししない（Bolt 34 の開発レビューの決定）
        assertThat(RoleAssignmentPolicy.oversightChanges(Set.of(Role.SALES), Set.of(Role.SALES, Role.AUDITOR)))
                .containsExactly(Role.AUDITOR);
        assertThat(RoleAssignmentPolicy.oversightChanges(Set.of(Role.SYSTEM_ADMIN), Set.of(Role.AUDITOR)))
                .containsExactlyInAnyOrder(Role.SYSTEM_ADMIN, Role.AUDITOR);
    }

    @Test
    void 監督の役割を残したままの変更は監督の変更にならない() {
        assertThat(RoleAssignmentPolicy.oversightChanges(Set.of(Role.AUDITOR), Set.of(Role.AUDITOR, Role.SALES)))
                .isEmpty();
    }

    @Test
    void 業務の役割だけを取り出す() {
        assertThat(RoleAssignmentPolicy.businessRolesOf(Set.of(Role.SYSTEM_ADMIN, Role.SALES, Role.AUDITOR)))
                .containsExactly(Role.SALES);
    }

    @Test
    void 画面で付けられるのは企業の種類に合う業務の役割() {
        assertThat(RoleAssignmentPolicy.assignableRoles(CompanyKind.SHIPPER)).containsExactly(Role.SHIPPER);
        assertThat(RoleAssignmentPolicy.assignableRoles(CompanyKind.OPERATOR))
                .containsExactlyInAnyOrder(
                        Role.SALES,
                        Role.ROUTE_DESIGNER,
                        Role.TRACKING_MANAGER,
                        Role.DATA_STEWARD,
                        Role.CUSTOMER_SUPPORT);
        assertThat(RoleAssignmentPolicy.assignableRoles(CompanyKind.CONSIGNEE)).containsExactly(Role.CONSIGNEE);
    }

    @Test
    void 荷主企業には荷主担当者だけを付けられる() {
        assertThat(RoleAssignmentPolicy.unfitRoles(CompanyKind.SHIPPER, EnumSet.allOf(Role.class)))
                .containsExactlyInAnyOrderElementsOf(EnumSet.complementOf(EnumSet.of(Role.SHIPPER)));
    }

    @Test
    void A社には荷主担当者と荷受人のほかの7役割を付けられる() {
        assertThat(RoleAssignmentPolicy.unfitRoles(CompanyKind.OPERATOR, EnumSet.allOf(Role.class)))
                .containsExactlyInAnyOrder(Role.SHIPPER, Role.CONSIGNEE);
    }

    @ParameterizedTest(name = "荷受人の企業には {0} を付けられない")
    @EnumSource(value = Role.class, mode = EnumSource.Mode.EXCLUDE, names = "CONSIGNEE")
    void 荷受人の企業には荷受人のほかの役割は付けられない(Role role) {
        assertThat(RoleAssignmentPolicy.unfitRoles(CompanyKind.CONSIGNEE, Set.of(role)))
                .containsExactly(role);
    }

    @Test
    void 荷受人の企業には荷受人だけを付けられる() {
        assertThat(RoleAssignmentPolicy.unfitRoles(CompanyKind.CONSIGNEE, Set.of(Role.CONSIGNEE)))
                .isEmpty();
        assertThat(RoleAssignmentPolicy.conflicts(Set.of(Role.CONSIGNEE))).isEmpty();
    }

    @Test
    void 企業の種類に合う役割だけなら空() {
        assertThat(RoleAssignmentPolicy.unfitRoles(CompanyKind.SHIPPER, Set.of(Role.SHIPPER)))
                .isEmpty();
        assertThat(RoleAssignmentPolicy.unfitRoles(CompanyKind.OPERATOR, Set.of(Role.SALES, Role.ROUTE_DESIGNER)))
                .isEmpty();
    }

    // 監督の役割を持つか（Bolt 34d。利用停止と再開を画面で扱わない相手）

    @ParameterizedTest(name = "{0} を持つ利用者は監督の役割を持つ")
    @EnumSource(
            value = Role.class,
            names = {"SYSTEM_ADMIN", "AUDITOR"})
    void システム管理者か監査担当者を持てば監督の役割を持つ(Role oversight) {
        assertThat(RoleAssignmentPolicy.holdsOversightRole(Set.of(oversight))).isTrue();
    }

    @Test
    void 業務の役割だけなら監督の役割を持たない() {
        assertThat(RoleAssignmentPolicy.holdsOversightRole(BUSINESS_ROLES)).isFalse();
    }

    @Test
    void 監督の役割と業務の役割を併せて持てば監督の役割を持つ() {
        assertThat(RoleAssignmentPolicy.holdsOversightRole(Set.of(Role.SALES, Role.AUDITOR)))
                .isTrue();
    }

    @ParameterizedTest(name = "{0} を持つ利用者には担当範囲がある")
    @EnumSource(
            value = Role.class,
            names = {"SALES", "ROUTE_DESIGNER", "TRACKING_MANAGER", "CUSTOMER_SUPPORT"})
    void 業務の4つの役割のどれかを持てば担当範囲がある(Role scoped) {
        // Bolt 38e の決定 (10)。担当案件を担当企業で近似する役割
        assertThat(RoleAssignmentPolicy.holdsAssignmentScopedRole(Set.of(scoped)))
                .isTrue();
    }

    @ParameterizedTest(name = "{0} だけの利用者には担当範囲がない")
    @EnumSource(
            value = Role.class,
            names = {"SHIPPER", "DATA_STEWARD", "SYSTEM_ADMIN", "AUDITOR"})
    void 荷主とデータ責任者と監督の役割だけなら担当範囲がない(Role unscoped) {
        assertThat(RoleAssignmentPolicy.holdsAssignmentScopedRole(Set.of(unscoped)))
                .isFalse();
    }

    @Test
    void 役割がなければ担当範囲がない() {
        assertThat(RoleAssignmentPolicy.holdsAssignmentScopedRole(Set.of())).isFalse();
    }
}

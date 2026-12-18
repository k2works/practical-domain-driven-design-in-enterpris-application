package com.example.cargotracker.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * DE-15（参照許可を取り消した）には、identity の外の購読者を足さない（IA-INV-06。W14 の Bolt 92。Bolt 110-4、レビュー J-7）。荷受人への開示は、
 * 許可の状態を request ごとに引いて判断する。購読して許可の写しを持つと、取消しの直後に既存の session でも参照できる穴ができる。
 */
@AnalyzeClasses(packages = "com.example.cargotracker", importOptions = ImportOption.DoNotIncludeTests.class)
class AccessGrantEventArchitectureTest {

    @ArchTest
    static final ArchRule DE15はidentity以外が参照しない = noClasses()
            .that()
            .resideInAPackage("com.example.cargotracker..")
            .and()
            .resideOutsideOfPackage("com.example.cargotracker.identity..")
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("com.example.cargotracker.identity.domain.events.AccessGrantRevoked")
            .because("DE-15 は購読しない。荷受人への開示は許可の状態を request ごとに引く（IA-INV-06）");
}

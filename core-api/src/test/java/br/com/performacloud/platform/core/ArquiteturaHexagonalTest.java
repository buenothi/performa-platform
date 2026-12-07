package br.com.performacloud.platform.core;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/**
 * Dentro de cada módulo: o domínio não depende de framework nem das outras camadas, e a aplicação não depende dos
 * adaptadores. O {@link ModularidadeTest} cuida das fronteiras entre módulos; este, das camadas dentro deles.
 */
class ArquiteturaHexagonalTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("br.com.performacloud.platform.core");

    @Test
    void dominioNaoDependeDeFramework() {
        noClasses().that().resideInAPackage("..internal.dominio..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "jakarta.persistence..", "org.hibernate..", "jakarta.validation..",
                        "com.fasterxml.jackson..", "tools.jackson..")
                .because("o domínio é Java puro, testável sem Spring")
                .check(CLASSES);
    }

    @Test
    void dominioNaoConheceAplicacaoNemAdaptadores() {
        noClasses().that().resideInAPackage("..internal.dominio..")
                .should().dependOnClassesThat().resideInAnyPackage("..internal.aplicacao..", "..internal.adaptadores..")
                .check(CLASSES);
    }

    @Test
    void aplicacaoNaoConheceAdaptadores() {
        noClasses().that().resideInAPackage("..internal.aplicacao..")
                .should().dependOnClassesThat().resideInAPackage("..internal.adaptadores..")
                .because("a aplicação fala com o mundo só por portas")
                .check(CLASSES);
    }

    @Test
    void aplicacaoNaoUsaJpaNemHttp() {
        noClasses().that().resideInAPackage("..internal.aplicacao..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "jakarta.persistence..", "org.hibernate..", "org.springframework.data..",
                        "org.springframework.orm..", "org.springframework.web..", "org.springframework.http..")
                .check(CLASSES);
    }
}

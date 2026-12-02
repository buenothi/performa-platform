package br.com.performacloud.platform.core;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Quebra o build se um módulo acessar o pacote interno de outro (ADR-001). */
class ModularidadeTest {

    private final ApplicationModules modules = ApplicationModules.of(CoreApiApplication.class);

    @Test
    void modulosRespeitamAsFronteiras() {
        modules.verify();
    }

    @Test
    void geraDocumentacaoDosModulos() {
        new Documenter(modules).writeModulesAsPlantUml().writeIndividualModulesAsPlantUml();
    }
}

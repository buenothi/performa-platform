package br.com.performacloud.platform.core.painel;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** O que outros módulos (ex.: alertas) podem perguntar ao Painel: onde cada empresa do ciclo está e com quem. */
public interface PainelDoTime {

    /** Empresas ainda no ciclo (Lead a Onboarding), da parada há mais tempo para a mais recente. */
    List<EmpresaNoCiclo> empresasNoCiclo();

    /**
     * @param comQuem {@code CLIENTE} ou {@code TIME}
     * @param proximoPasso um de {@code ACEITE_DO_CONTRATO}, {@code INICIO_DA_VIGENCIA}, {@code COMPLETAR_CADASTRO},
     *                     {@code ENVIAR_CONTRATO}, {@code CRIAR_CONTRATO}, {@code AVANCAR_ESTAGIO}
     * @param diasParada dias inteiros desde a última alteração da empresa
     */
    record EmpresaNoCiclo(UUID id, String nome, String estagio, String comQuem, String proximoPasso, long diasParada,
                          Instant atualizadoEm) {
    }
}

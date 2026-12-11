package br.com.performacloud.platform.core.painel.internal.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Onde a empresa está parada e com quem. A regra das pendências é a mesma do cadastro no frontend
 * ({@code pendenciasDoCadastro}): sede confirmada, quantidade de usuários, ponto focal e signatário.
 *
 * @param pendencias ids das pendências abertas: {@code sede}, {@code usuarios}, {@code focal}, {@code signatario}
 * @param diasParada dias inteiros desde a última alteração da empresa
 */
public record SituacaoNoCiclo(List<String> pendencias, ComQuem comQuem, ProximoPasso proximoPasso, long diasParada) {

    /** Estágios em que a empresa ainda anda pelo ciclo; Ativo, Suspenso e Encerrado ficam fora do painel. */
    public static final Set<String> NO_CICLO = Set.of("LEAD", "DIAGNOSTICO", "PROPOSTA", "ONBOARDING");

    public enum ComQuem { CLIENTE, TIME }

    public enum ProximoPasso {
        /** Contrato enviado, esperando o aceite do cliente. */
        ACEITE_DO_CONTRATO,
        /** Contrato aceito, esperando o início da vigência. */
        INICIO_DA_VIGENCIA,
        /** Falta dado no cadastro (o cliente completa pelo Smart Cloud, ou o time por ele). */
        COMPLETAR_CADASTRO,
        /** Há um rascunho de contrato para revisar e enviar. */
        ENVIAR_CONTRATO,
        /** Cadastro pronto e nenhum contrato: hora de montar um. */
        CRIAR_CONTRATO,
        /** Ainda em Lead ou Diagnóstico, sem pendência: avançar o estágio. */
        AVANCAR_ESTAGIO
    }

    public static SituacaoNoCiclo avaliar(String estagio, Integer qtdUsuarios, boolean sedeConfirmada, Set<String> papeis,
                                          Set<String> contratosEmAndamento, Instant atualizadoEm, Instant agora) {
        List<String> pendencias = new ArrayList<>(4);
        if (!sedeConfirmada) {
            pendencias.add("sede");
        }
        if (qtdUsuarios == null || qtdUsuarios <= 0) {
            pendencias.add("usuarios");
        }
        if (!papeis.contains("FOCAL")) {
            pendencias.add("focal");
        }
        if (!papeis.contains("SIGNATARIO")) {
            pendencias.add("signatario");
        }

        ProximoPasso passo;
        if (contratosEmAndamento.contains("AGUARDANDO_ASSINATURA")) {
            passo = ProximoPasso.ACEITE_DO_CONTRATO;
        } else if (contratosEmAndamento.contains("ASSINADO")) {
            passo = ProximoPasso.INICIO_DA_VIGENCIA;
        } else if (!pendencias.isEmpty()) {
            passo = ProximoPasso.COMPLETAR_CADASTRO;
        } else if (contratosEmAndamento.contains("RASCUNHO")) {
            passo = ProximoPasso.ENVIAR_CONTRATO;
        } else if ("PROPOSTA".equals(estagio) || "ONBOARDING".equals(estagio)) {
            passo = ProximoPasso.CRIAR_CONTRATO;
        } else {
            passo = ProximoPasso.AVANCAR_ESTAGIO;
        }
        ComQuem comQuem = passo == ProximoPasso.ACEITE_DO_CONTRATO || passo == ProximoPasso.COMPLETAR_CADASTRO
                ? ComQuem.CLIENTE : ComQuem.TIME;
        long dias = Math.max(0, Duration.between(atualizadoEm, agora).toDays());
        return new SituacaoNoCiclo(List.copyOf(pendencias), comQuem, passo, dias);
    }
}

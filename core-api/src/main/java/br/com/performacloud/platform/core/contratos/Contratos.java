package br.com.performacloud.platform.core.contratos;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** O que outros módulos podem perguntar ao módulo Contratos. Respeita o Row Level Security do chamador. */
public interface Contratos {

    /**
     * Status dos contratos ainda em andamento (RASCUNHO, AGUARDANDO_ASSINATURA, ASSINADO) de cada empresa visível.
     * Empresas sem contrato em andamento ficam de fora.
     */
    Map<UUID, Set<String>> emAndamentoPorEmpresa();

    /** Contratos aguardando aceite, assinados esperando a vigência e ativos, para o painel do time. */
    List<ResumoDoContrato> resumosParaOPainel();

    /** Contratos enviados ao cliente que ainda esperam o aceite, do que espera há mais tempo para o mais novo. */
    List<AguardandoAceite> aguardandoAceite();

    /**
     * Contratos em vigor (ATIVO), para o faturamento mensal do módulo Financeiro.
     */
    List<ContratoEmVigor> emVigor();

    /**
     * @param vigenciaFim          último dia da vigência; com renovação automática, o faturamento continua depois dele
     * @param valorMensal          soma dos itens (valor mensal × quantidade)
     * @param valorImplantacao     soma das implantações, cobrada uma vez
     */
    record ContratoEmVigor(UUID contratoId, UUID empresaId, String numero, java.time.LocalDate vigenciaInicio,
                           java.time.LocalDate vigenciaFim, boolean renovacaoAutomatica,
                           java.math.BigDecimal valorMensal, java.math.BigDecimal valorImplantacao) {
    }

    /** @param desde quando o contrato foi enviado para aceite pela última vez */
    record AguardandoAceite(UUID contratoId, UUID empresaId, String numero, Instant desde) {
    }
}

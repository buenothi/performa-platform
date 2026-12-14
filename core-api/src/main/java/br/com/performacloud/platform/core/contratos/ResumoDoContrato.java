package br.com.performacloud.platform.core.contratos;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * O mínimo de um contrato para o painel do time.
 *
 * @param status       AGUARDANDO_ASSINATURA, ASSINADO ou ATIVO
 * @param desde        quando o contrato entrou no status atual (para "enviado há N dias")
 * @param valorMensal  soma dos itens (valor mensal × quantidade)
 */
public record ResumoDoContrato(UUID id, UUID empresaId, String numero, String status, Instant desde,
                               LocalDate vigenciaInicio, BigDecimal valorMensal, BigDecimal valorImplantacao,
                               Instant ativadoEm) {
}

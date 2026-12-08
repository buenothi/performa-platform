package br.com.performacloud.platform.core.contratos;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * O contrato entrou em vigor. É o gatilho do faturamento e, depois, do provisionamento (ADR-0010): leva o que eles
 * precisam saber, sem dado pessoal.
 */
public record ContratoAtivado(UUID eventId, UUID contratoId, UUID empresaId, String numero, LocalDate vigenciaInicio,
                              int vigenciaMeses, BigDecimal valorMensalTotal, BigDecimal valorImplantacaoTotal,
                              List<Item> itens, String ator, Instant ocorridoEm) {

    public record Item(String descricao, int quantidade, BigDecimal valorUnitario, BigDecimal valorImplantacao) {
    }
}

package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Regras do faturamento automático.
 *
 * @param diaVencimento    dia do mês em que as mensalidades vencem (1 a 28, para existir em todo mês)
 * @param antecedenciaDias quantos dias antes do vencimento a cobrança é gerada e enviada ao banco
 * @param multaPercentual  multa por atraso (até 2%)
 * @param jurosMensal      juros de mora ao mês (até 1%)
 * @param faturarDesde     competências anteriores a esta data não são geradas (evita faturar o passado ao ligar)
 * @param envioAutomatico  envia ao banco de cobrança sozinho quando ele está configurado
 */
public record ConfiguracaoFinanceira(int diaVencimento, int antecedenciaDias, FormaDePagamento forma,
                                     BigDecimal multaPercentual, BigDecimal jurosMensal, LocalDate faturarDesde,
                                     boolean envioAutomatico, Instant atualizadoEm, String atualizadoPor,
                                     long versao) {

    public ConfiguracaoFinanceira {
        if (diaVencimento < 1 || diaVencimento > 28) {
            throw new IllegalArgumentException("Dia de vencimento deve ficar entre 1 e 28");
        }
        if (antecedenciaDias < 0 || antecedenciaDias > 30) {
            throw new IllegalArgumentException("Antecedência deve ficar entre 0 e 30 dias");
        }
        if (forma == null) {
            forma = FormaDePagamento.INDEFINIDA;
        }
        if (multaPercentual == null || multaPercentual.signum() < 0 || multaPercentual.compareTo(new BigDecimal("2")) > 0) {
            throw new IllegalArgumentException("Multa deve ficar entre 0% e 2%");
        }
        if (jurosMensal == null || jurosMensal.signum() < 0 || jurosMensal.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Juros devem ficar entre 0% e 1% ao mês");
        }
        if (faturarDesde == null) {
            throw new IllegalArgumentException("Informe a partir de quando faturar");
        }
        faturarDesde = faturarDesde.withDayOfMonth(1);
    }

    /** Vencimento da mensalidade da competência. */
    public LocalDate vencimento(YearMonth competencia) {
        return competencia.atDay(diaVencimento);
    }
}

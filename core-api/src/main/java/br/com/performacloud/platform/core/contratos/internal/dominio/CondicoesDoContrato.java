package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.time.LocalDate;

/**
 * Condições comerciais do contrato. Padrões do desenho: 12 meses, IPCA, aviso prévio de 30 dias.
 *
 * @param fidelidadeMeses {@code null} quando não há fidelidade
 */
public record CondicoesDoContrato(LocalDate vigenciaInicio, int vigenciaMeses, boolean renovacaoAutomatica,
                                  IndiceReajuste indiceReajuste, int avisoPrevioDias, Integer fidelidadeMeses) {

    public static final int VIGENCIA_PADRAO_MESES = 12;
    public static final int AVISO_PREVIO_PADRAO_DIAS = 30;

    public CondicoesDoContrato {
        if (vigenciaMeses < 1 || vigenciaMeses > 120) {
            throw new IllegalArgumentException("Vigência deve ficar entre 1 e 120 meses");
        }
        if (indiceReajuste == null) {
            indiceReajuste = IndiceReajuste.IPCA;
        }
        if (avisoPrevioDias < 0 || avisoPrevioDias > 365) {
            throw new IllegalArgumentException("Aviso prévio deve ficar entre 0 e 365 dias");
        }
        if (fidelidadeMeses != null && (fidelidadeMeses < 1 || fidelidadeMeses > vigenciaMeses)) {
            throw new IllegalArgumentException("Fidelidade deve ficar entre 1 mês e a vigência");
        }
    }

    /** Último dia de vigência: início + meses − 1 dia. */
    public LocalDate vigenciaFim() {
        return vigenciaInicio == null ? null : vigenciaInicio.plusMonths(vigenciaMeses).minusDays(1);
    }
}

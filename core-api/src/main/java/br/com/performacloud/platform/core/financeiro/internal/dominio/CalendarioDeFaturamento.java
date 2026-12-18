package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Quais competências de um contrato já devem estar faturadas em {@code hoje}. A mensalidade de um mês é gerada
 * {@code antecedenciaDias} antes do vencimento. A primeira competência é o mês do início da vigência; a última, o mês
 * do fim (sem fim quando a renovação é automática). Nada antes de {@code faturarDesde}.
 */
public final class CalendarioDeFaturamento {

    private CalendarioDeFaturamento() {
    }

    public static List<YearMonth> competenciasDevidas(LocalDate vigenciaInicio, LocalDate vigenciaFim,
                                                      boolean renovacaoAutomatica, ConfiguracaoFinanceira config,
                                                      LocalDate hoje) {
        if (vigenciaInicio == null) {
            return List.of();
        }
        YearMonth primeira = YearMonth.from(vigenciaInicio);
        YearMonth desde = YearMonth.from(config.faturarDesde());
        if (primeira.isBefore(desde)) {
            primeira = desde;
        }
        YearMonth ultima = renovacaoAutomatica || vigenciaFim == null ? null : YearMonth.from(vigenciaFim);
        List<YearMonth> devidas = new ArrayList<>();
        for (YearMonth m = primeira; ultima == null || !m.isAfter(ultima); m = m.plusMonths(1)) {
            LocalDate geraEm = config.vencimento(m).minusDays(config.antecedenciaDias());
            if (geraEm.isAfter(hoje)) {
                break;
            }
            devidas.add(m);
            if (devidas.size() > 240) {
                break;
            }
        }
        return devidas;
    }
}

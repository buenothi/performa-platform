package br.com.performacloud.platform.core.painel.internal.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Números do ciclo de vida num período, calculados a partir das mudanças de estágio.
 *
 * @param tempoMedioPorEstagio dias médios que as empresas ficaram em cada estágio, contando só as passagens que
 *                             terminaram dentro do período (estágio sem saída no período fica de fora)
 * @param entradasPorEstagio   quantas vezes uma empresa entrou em cada estágio no período (LEAD = empresas novas)
 * @param cicloMedioDias       dias médios entre a entrada em Lead e a primeira ativação, para as empresas ativadas no
 *                             período; null se nenhuma
 * @param ciclosConcluidos     empresas ativadas pela primeira vez no período
 */
public record IndicadoresDoCiclo(Map<String, Double> tempoMedioPorEstagio, Map<String, Long> entradasPorEstagio,
                                 Double cicloMedioDias, long ciclosConcluidos) {

    private static final double SEGUNDOS_POR_DIA = 86_400d;

    public static IndicadoresDoCiclo calcular(List<MudancaDeEstagio> mudancas, Instant inicio, Instant fim) {
        Map<UUID, List<MudancaDeEstagio>> porEmpresa = new HashMap<>();
        for (MudancaDeEstagio m : mudancas) {
            porEmpresa.computeIfAbsent(m.empresaId(), k -> new ArrayList<>()).add(m);
        }

        Map<String, double[]> somaEQuantidade = new TreeMap<>();
        Map<String, Long> entradas = new TreeMap<>();
        double somaCiclos = 0;
        long ciclos = 0;

        for (List<MudancaDeEstagio> daEmpresa : porEmpresa.values()) {
            daEmpresa.sort(Comparator.comparing(MudancaDeEstagio::em));
            Instant entradaEmLead = null;
            boolean jaAtivou = false;
            for (int i = 0; i < daEmpresa.size(); i++) {
                MudancaDeEstagio atual = daEmpresa.get(i);
                boolean noPeriodo = dentro(atual.em(), inicio, fim);
                if (noPeriodo) {
                    entradas.merge(atual.para(), 1L, Long::sum);
                }
                if (atual.de() == null && entradaEmLead == null) {
                    entradaEmLead = atual.em();
                }
                if ("ATIVO".equals(atual.para()) && !jaAtivou) {
                    jaAtivou = true;
                    if (noPeriodo && entradaEmLead != null) {
                        somaCiclos += dias(entradaEmLead, atual.em());
                        ciclos++;
                    }
                }
                if (i + 1 < daEmpresa.size()) {
                    Instant saida = daEmpresa.get(i + 1).em();
                    if (dentro(saida, inicio, fim)) {
                        double[] sq = somaEQuantidade.computeIfAbsent(atual.para(), k -> new double[2]);
                        sq[0] += dias(atual.em(), saida);
                        sq[1]++;
                    }
                }
            }
        }

        Map<String, Double> medias = new LinkedHashMap<>();
        somaEQuantidade.forEach((estagio, sq) -> medias.put(estagio, umaCasa(sq[0] / sq[1])));
        return new IndicadoresDoCiclo(medias, entradas, ciclos == 0 ? null : umaCasa(somaCiclos / ciclos), ciclos);
    }

    private static boolean dentro(Instant quando, Instant inicio, Instant fim) {
        return !quando.isBefore(inicio) && !quando.isAfter(fim);
    }

    private static double dias(Instant de, Instant ate) {
        return Math.max(0, Duration.between(de, ate).getSeconds()) / SEGUNDOS_POR_DIA;
    }

    private static double umaCasa(double valor) {
        return Math.round(valor * 10) / 10d;
    }
}

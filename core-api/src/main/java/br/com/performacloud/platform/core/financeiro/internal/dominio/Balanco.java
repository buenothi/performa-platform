package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Balanço patrimonial numa data (Lei 6.404, art. 178): Ativo de um lado; Passivo e Patrimônio Líquido do outro. O
 * resultado das contas de receita e despesa ainda não transferido para Lucros acumulados entra no PL como
 * "Resultado do período", para o balanço fechar a qualquer dia.
 *
 * @param ate   inclusive
 * @param fechado ativo = passivo + patrimônio líquido
 */
public record Balanco(LocalDate ate, List<Linha> ativo, List<Linha> passivo, List<Linha> patrimonioLiquido,
                      BigDecimal resultadoDoPeriodo, BigDecimal totalAtivo, BigDecimal totalPassivo,
                      BigDecimal totalPatrimonioLiquido, BigDecimal totalPassivoEPatrimonio, boolean fechado) {

    /** Valor no sentido do grupo: redutoras (ex.: depreciação acumulada) aparecem negativas. */
    public record Linha(UUID contaId, String codigo, String nome, int nivel, TipoDeConta tipo, BigDecimal valor) {
    }

    public static Balanco montar(PlanoDeContas plano, Map<UUID, Movimento> ateAData, LocalDate ate,
                                 boolean comZeradas) {
        Map<UUID, Movimento> somas = Balancete.Somas.acumular(plano, ateAData);
        List<Linha> ativo = new ArrayList<>();
        List<Linha> passivo = new ArrayList<>();
        List<Linha> pl = new ArrayList<>();
        BigDecimal totalAtivo = Dinheiro.ZERO;
        BigDecimal totalPassivo = Dinheiro.ZERO;
        BigDecimal totalPl = Dinheiro.ZERO;
        BigDecimal resultado = Dinheiro.ZERO;
        for (Conta c : plano.contas()) {
            Movimento m = somas.getOrDefault(c.id(), Movimento.NENHUM);
            if (c.grupo().resultado()) {
                if (c.tipo() == TipoDeConta.ANALITICA) {
                    resultado = resultado.add(m.creditos().subtract(m.debitos()));
                }
                continue;
            }
            BigDecimal valor = c.grupo().natureza().saldo(m.debitos(), m.creditos());
            if (c.nivel() == 1 && c.grupo() == GrupoContabil.PASSIVO) {
                // A conta "2" soma passivo e PL: o total vem das linhas de cada lado.
                continue;
            }
            if (!comZeradas && valor.signum() == 0 && m.zerado()) {
                continue;
            }
            Linha linha = new Linha(c.id(), c.codigo(), c.nome(), c.nivel(), c.tipo(), valor);
            switch (c.grupo()) {
                case ATIVO -> {
                    ativo.add(linha);
                    if (c.tipo() == TipoDeConta.ANALITICA) {
                        totalAtivo = totalAtivo.add(valor);
                    }
                }
                case PASSIVO -> {
                    passivo.add(linha);
                    if (c.tipo() == TipoDeConta.ANALITICA) {
                        totalPassivo = totalPassivo.add(valor);
                    }
                }
                case PATRIMONIO_LIQUIDO -> {
                    pl.add(linha);
                    if (c.tipo() == TipoDeConta.ANALITICA) {
                        totalPl = totalPl.add(valor);
                    }
                }
                default -> {
                }
            }
        }
        totalPl = totalPl.add(resultado);
        BigDecimal passivoEPl = totalPassivo.add(totalPl);
        return new Balanco(ate, ativo, passivo, pl, resultado, totalAtivo, totalPassivo, totalPl, passivoEPl,
                totalAtivo.compareTo(passivoEPl) == 0);
    }
}

package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Demonstração do Resultado do Exercício (NBC TG 26, art. 187 da Lei 6.404) do período. Valores com sinal: o que
 * aumenta o resultado é positivo; deduções, custos e despesas aparecem negativos.
 */
public record Dre(LocalDate de, LocalDate ate, List<Secao> secoes, BigDecimal receitaLiquida, BigDecimal lucroBruto,
                  BigDecimal resultadoOperacional, BigDecimal resultadoAntesDosTributos,
                  BigDecimal resultadoLiquido) {

    public record Secao(ClasseDre classe, String rotulo, BigDecimal total, List<Item> contas) {
    }

    public record Item(UUID contaId, String codigo, String nome, BigDecimal valor) {
    }

    public static Dre montar(PlanoDeContas plano, Map<UUID, Movimento> doPeriodo, LocalDate de, LocalDate ate) {
        Map<ClasseDre, List<Item>> itens = new EnumMap<>(ClasseDre.class);
        Map<ClasseDre, BigDecimal> totais = new EnumMap<>(ClasseDre.class);
        for (ClasseDre c : ClasseDre.values()) {
            itens.put(c, new ArrayList<>());
            totais.put(c, Dinheiro.ZERO);
        }
        for (Conta c : plano.contas()) {
            if (!c.grupo().resultado() || c.tipo() != TipoDeConta.ANALITICA) {
                continue;
            }
            Movimento m = doPeriodo.get(c.id());
            if (m == null || m.zerado()) {
                continue;
            }
            BigDecimal valor = m.creditos().subtract(m.debitos());
            ClasseDre classe = plano.classeDre(c.id());
            itens.get(classe).add(new Item(c.id(), c.codigo(), c.nome(), valor));
            totais.merge(classe, valor, BigDecimal::add);
        }
        List<Secao> secoes = new ArrayList<>();
        for (ClasseDre c : ClasseDre.values()) {
            secoes.add(new Secao(c, c.rotulo(), totais.get(c), itens.get(c)));
        }
        BigDecimal liquida = totais.get(ClasseDre.RECEITA_BRUTA).add(totais.get(ClasseDre.DEDUCAO));
        BigDecimal bruto = liquida.add(totais.get(ClasseDre.CUSTO));
        BigDecimal operacional = bruto.add(totais.get(ClasseDre.DESPESA_OPERACIONAL))
                .add(totais.get(ClasseDre.OUTRAS_RECEITAS)).add(totais.get(ClasseDre.OUTRAS_DESPESAS));
        BigDecimal antes = operacional.add(totais.get(ClasseDre.RECEITA_FINANCEIRA))
                .add(totais.get(ClasseDre.DESPESA_FINANCEIRA));
        BigDecimal liquido = antes.add(totais.get(ClasseDre.TRIBUTOS_SOBRE_LUCRO));
        return new Dre(de, ate, secoes, liquida, bruto, operacional, antes, liquido);
    }
}

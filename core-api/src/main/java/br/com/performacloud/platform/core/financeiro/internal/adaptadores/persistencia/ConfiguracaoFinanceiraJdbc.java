package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.data;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.ts;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.FormaDePagamento;

@Repository
class ConfiguracaoFinanceiraJdbc implements ConfiguracaoRepositorio {

    private static final java.util.UUID ID = new java.util.UUID(0, 1);

    private final JdbcClient jdbc;

    ConfiguracaoFinanceiraJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ConfiguracaoFinanceira carregar() {
        return jdbc.sql("""
                select dia_vencimento, antecedencia_dias, forma_pagamento, multa_percentual, juros_mensal, faturar_desde,
                       envio_automatico, atualizado_em, atualizado_por, versao
                  from financeiro.configuracao where id = 1
                """).query((rs, i) -> new ConfiguracaoFinanceira(rs.getInt("dia_vencimento"),
                        rs.getInt("antecedencia_dias"), FormaDePagamento.valueOf(rs.getString("forma_pagamento")),
                        rs.getBigDecimal("multa_percentual"), rs.getBigDecimal("juros_mensal"),
                        data(rs, "faturar_desde"), rs.getBoolean("envio_automatico"), instante(rs, "atualizado_em"),
                        rs.getString("atualizado_por"), rs.getLong("versao"))).single();
    }

    @Override
    public ConfiguracaoFinanceira salvar(ConfiguracaoFinanceira c) {
        int linhas = jdbc.sql("""
                update financeiro.configuracao set dia_vencimento = :dia, antecedencia_dias = :antecedencia,
                    forma_pagamento = :forma, multa_percentual = :multa, juros_mensal = :juros, faturar_desde = :desde,
                    envio_automatico = :envio, atualizado_em = :em, atualizado_por = :por, versao = versao + 1
                 where id = 1 and versao = :versao
                """).param("dia", c.diaVencimento()).param("antecedencia", c.antecedenciaDias())
                .param("forma", c.forma().name()).param("multa", c.multaPercentual()).param("juros", c.jurosMensal())
                .param("desde", data(c.faturarDesde())).param("envio", c.envioAutomatico())
                .param("em", ts(c.atualizadoEm())).param("por", c.atualizadoPor()).param("versao", c.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Configuração do financeiro", ID);
        }
        return carregar();
    }
}

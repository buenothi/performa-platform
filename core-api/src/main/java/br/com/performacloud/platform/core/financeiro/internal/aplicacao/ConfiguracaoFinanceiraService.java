package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoRepositorio;

/** Regras do faturamento (dia de vencimento, antecedência, multa e juros). */
@Service
@Transactional
public class ConfiguracaoFinanceiraService {

    private final ConfiguracaoRepositorio repositorio;
    private final Clock clock;

    ConfiguracaoFinanceiraService(ConfiguracaoRepositorio repositorio, Clock clock) {
        this.repositorio = repositorio;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ConfiguracaoFinanceira carregar() {
        return repositorio.carregar();
    }

    public ConfiguracaoFinanceira salvar(ConfiguracaoFinanceira nova, String autor) {
        return repositorio.salvar(new ConfiguracaoFinanceira(nova.diaVencimento(), nova.antecedenciaDias(), nova.forma(),
                nova.multaPercentual(), nova.jurosMensal(), nova.faturarDesde(), nova.envioAutomatico(),
                clock.instant(), autor, nova.versao()));
    }
}

package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Porta da linha única de configuração do financeiro. */
public interface ConfiguracaoRepositorio {

    ConfiguracaoFinanceira carregar();

    /** Lança {@code VersaoDesatualizadaException} se a versão não bater. */
    ConfiguracaoFinanceira salvar(ConfiguracaoFinanceira config);
}

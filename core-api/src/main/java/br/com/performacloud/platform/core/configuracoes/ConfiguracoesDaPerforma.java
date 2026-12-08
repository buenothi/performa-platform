package br.com.performacloud.platform.core.configuracoes;

/** O que outros módulos podem perguntar ao módulo Configurações. */
public interface ConfiguracoesDaPerforma {

    /** Dados atuais da Performa: os salvos em Configurações ou, se ninguém salvou ainda, os da variável de ambiente. */
    DadosDaPerforma dadosDaPerforma();
}

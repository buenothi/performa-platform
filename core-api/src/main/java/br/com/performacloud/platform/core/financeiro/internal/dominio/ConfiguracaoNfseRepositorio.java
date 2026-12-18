package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Porta da configuração da NFS-e (uma linha). */
public interface ConfiguracaoNfseRepositorio {

    ConfiguracaoNfse carregar();

    /** Grava se a versão bate; senão lança VersaoDesatualizadaException. */
    ConfiguracaoNfse salvar(ConfiguracaoNfse config, String autor);
}

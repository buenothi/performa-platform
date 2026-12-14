package br.com.performacloud.platform.core.arquivos.internal.dominio;

import java.time.Instant;

/** Destino dos arquivos novos. Sem nada salvo, é o banco. */
public record ConfiguracaoDoArmazenamento(Destino destino, long versao, Instant atualizadoEm, String atualizadoPor) {

    public static ConfiguracaoDoArmazenamento padrao() {
        return new ConfiguracaoDoArmazenamento(Destino.BANCO, 0, null, null);
    }

    public boolean salva() {
        return atualizadoEm != null;
    }
}

package br.com.performacloud.platform.core.configuracoes.internal.dominio;

public class CofreIndisponivelException extends RuntimeException {

    public CofreIndisponivelException() {
        super("O servidor ainda não tem a chave para guardar segredos. Configure PERFORMA_CHAVE_SEGREDOS no deploy/.env "
                + "(gere com: openssl rand -base64 32) e reinicie a Core API.");
    }
}

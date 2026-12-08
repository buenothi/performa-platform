package br.com.performacloud.platform.core.configuracoes.internal.dominio;

/**
 * Porta: cifra segredos antes de irem ao banco. {@code contexto} amarra o texto cifrado ao campo (ex.: {@code ASAAS.api_key}),
 * para que não dê para copiar o valor de um campo para outro.
 */
public interface Cofre {

    /** Falso quando o servidor não tem chave configurada: aí não dá para gravar segredo. */
    boolean disponivel();

    String cifrar(String texto, String contexto);

    String decifrar(String cifrado, String contexto);
}

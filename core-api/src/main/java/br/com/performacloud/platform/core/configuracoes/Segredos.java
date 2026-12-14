package br.com.performacloud.platform.core.configuracoes;

/**
 * Cifra segredos de outros módulos com a mesma chave das integrações ({@code PERFORMA_CHAVE_SEGREDOS}, AES-256-GCM).
 * O {@code contexto} amarra o texto cifrado ao dono (ex.: {@code TELEFONIA.ramal.<usuario>}): um valor copiado para
 * outro registro não decifra.
 */
public interface Segredos {

    /** Falso quando o servidor não tem a chave: aí não dá para gravar segredo. */
    boolean disponivel();

    String cifrar(String texto, String contexto);

    String decifrar(String cifrado, String contexto);
}

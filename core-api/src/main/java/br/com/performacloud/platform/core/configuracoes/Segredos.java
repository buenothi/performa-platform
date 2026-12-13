package br.com.performacloud.platform.core.configuracoes;

/**
 * Cifra segredos que outros módulos guardam no próprio banco (ex.: os tokens OAuth das agendas), com a mesma chave
 * {@code PERFORMA_CHAVE_SEGREDOS} e o mesmo AES-256-GCM de Configurações &gt; Integrações.
 * {@code contexto} amarra o texto cifrado ao lugar onde ele mora (ex.: {@code AGENDA.<id>.refresh}): copiado para
 * outro lugar, não abre.
 */
public interface Segredos {

    /** Falso quando o servidor não tem a chave: aí não dá para guardar segredo nenhum. */
    boolean disponivel();

    String cifrar(String texto, String contexto);

    String decifrar(String cifrado, String contexto);
}

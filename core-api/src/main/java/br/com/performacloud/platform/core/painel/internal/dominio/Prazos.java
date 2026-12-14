package br.com.performacloud.platform.core.painel.internal.dominio;

/** Prazos que fazem algo aparecer como atrasado no painel. Mudou aqui, muda na tela (vêm na resposta). */
public final class Prazos {

    /** Dias sem alteração para a empresa contar como parada. */
    public static final int DIAS_PARADA = 14;

    /** Dias com o contrato enviado sem aceite para contar como atrasado. */
    public static final int DIAS_SEM_ACEITE = 7;

    private Prazos() {
    }
}

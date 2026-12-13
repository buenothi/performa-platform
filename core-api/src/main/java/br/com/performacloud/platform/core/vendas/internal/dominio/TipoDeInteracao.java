package br.com.performacloud.platform.core.vendas.internal.dominio;

/** Itens da linha do tempo. Os quatro últimos são anotados pelo sistema, não pela pessoa. */
public enum TipoDeInteracao {
    NOTA,
    LIGACAO,
    WHATSAPP,
    EMAIL,
    REUNIAO,
    MENSAGEM_REDE,
    ESTAGIO,
    TAREFA_CONCLUIDA,
    CONVERSAO,
    CRIACAO;

    /** Os tipos que a pessoa pode registrar à mão. */
    public boolean manual() {
        return ordinal() <= MENSAGEM_REDE.ordinal();
    }

    static TipoDeInteracao de(TipoDeTarefa tipo) {
        return tipo == TipoDeTarefa.OUTRO ? NOTA : valueOf(tipo.name());
    }
}

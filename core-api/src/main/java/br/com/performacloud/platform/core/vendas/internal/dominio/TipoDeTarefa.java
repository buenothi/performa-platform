package br.com.performacloud.platform.core.vendas.internal.dominio;

/** O que fazer na tarefa. Ao concluir, vira uma interação do mesmo tipo na linha do tempo (OUTRO vira NOTA). */
public enum TipoDeTarefa {
    LIGACAO,
    WHATSAPP,
    EMAIL,
    REUNIAO,
    MENSAGEM_REDE,
    OUTRO
}

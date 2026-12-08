package br.com.performacloud.platform.core.contratos.internal.aplicacao;

import java.util.UUID;

/**
 * Porta para a assinatura eletrônica (ADR-0007). O MVP usa aceite simples dentro do Smart Cloud; a Clicksign entra
 * como outro adaptador, criando o envelope aqui e confirmando por webhook.
 */
public interface ProvedorAssinatura {

    /** Nome gravado no documento (ACEITE_SIMPLES, CLICKSIGN...). */
    String nome();

    /** Abre a assinatura do documento. Devolve o identificador do envelope no provedor, ou {@code null}. */
    String enviar(UUID contratoId, String chaveDoArquivo, String hashSha256);
}

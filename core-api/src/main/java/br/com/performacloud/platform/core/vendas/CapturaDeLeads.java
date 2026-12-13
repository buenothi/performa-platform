package br.com.performacloud.platform.core.vendas;

import java.util.UUID;

/**
 * Porta de entrada dos leads que chegam sozinhos: Meta Lead Ads (Facebook e Instagram), LinkedIn Lead Gen Forms,
 * formulário do site, um fluxo do n8n. O adaptador de cada plataforma (webhook) traduz o que recebeu para
 * {@link LeadCapturado} e chama {@link #registrar}. Quem chama precisa estar num contexto de tenant OPERADOR.
 */
public interface CapturaDeLeads {

    /**
     * Cria o lead no estágio Novo, ou devolve o que já existe com o mesmo {@code canal} e {@code idExterno} (o
     * webhook pode chegar mais de uma vez).
     *
     * @return o id do lead
     */
    UUID registrar(LeadCapturado lead);

    /**
     * @param canal FACEBOOK, INSTAGRAM, LINKEDIN, WHATSAPP, GOOGLE, SITE, INDICACAO, EVENTO, PROSPECCAO ou OUTRO
     * @param idExterno id do lead na plataforma de origem (leadgen_id na Meta, por exemplo); evita duplicar
     * @param campanha nome da campanha ou do formulário, para comparar campanhas no funil
     * @param observacoes respostas do formulário, em texto
     */
    record LeadCapturado(String canal, String idExterno, String campanha, String nome, String empresa, String email,
                         String telefone, String observacoes) {
    }
}

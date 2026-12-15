package br.com.performacloud.platform.core.vendas;

import java.util.UUID;

/**
 * Porta de entrada dos leads que chegam sozinhos: a página pública de captura (Smart Cloud /conhecer), Meta Lead Ads
 * (Facebook e Instagram), LinkedIn Lead Gen Forms, um fluxo do n8n. O adaptador de cada origem traduz o que recebeu
 * para {@link LeadCapturado} e chama {@link #registrar}. Quem chama precisa estar num contexto de tenant OPERADOR.
 */
public interface CapturaDeLeads {

    /**
     * Cria o lead no estágio Novo, com o responsável da vez no rodízio, e publica {@link LeadRecebido}. Não duplica:
     * devolve o lead que já existe quando chega de novo o mesmo {@code canal} + {@code idExterno} (o webhook pode
     * repetir) ou quando a pessoa já tem um lead em aberto com o mesmo WhatsApp ou e-mail (nesse caso anota na
     * linha do tempo que ela voltou).
     *
     * @return o id do lead
     */
    UUID registrar(LeadCapturado lead);

    /**
     * @param canal FACEBOOK, INSTAGRAM, LINKEDIN, WHATSAPP, GOOGLE, SITE, INDICACAO, EVENTO, PROSPECCAO ou OUTRO; nulo
     *              para deduzir do {@code utm.source} (sem source, SITE)
     * @param idExterno id do lead na plataforma de origem (leadgen_id na Meta, por exemplo); evita duplicar
     * @param campanha nome da campanha ou do formulário; nulo usa o {@code utm.campaign}
     * @param observacoes respostas do formulário, em texto
     * @param utm parâmetros UTM do link de onde a pessoa veio (pode ser nulo)
     */
    record LeadCapturado(String canal, String idExterno, String campanha, String nome, String empresa, String email,
                         String telefone, String whatsapp, String observacoes, Utm utm) {

        /** Sem WhatsApp e sem UTM (formato da primeira versão da porta). */
        public LeadCapturado(String canal, String idExterno, String campanha, String nome, String empresa, String email,
                             String telefone, String observacoes) {
            this(canal, idExterno, campanha, nome, empresa, email, telefone, null, observacoes, null);
        }
    }

    /** {@code utm_source}, {@code utm_medium}, {@code utm_campaign} e {@code utm_content} do link. */
    record Utm(String source, String medium, String campaign, String content) {
    }
}

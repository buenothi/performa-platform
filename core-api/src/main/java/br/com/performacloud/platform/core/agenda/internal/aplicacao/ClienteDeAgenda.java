package br.com.performacloud.platform.core.agenda.internal.aplicacao;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import br.com.performacloud.platform.core.agenda.EventoDeAgenda;
import br.com.performacloud.platform.core.agenda.internal.dominio.Provedor;

/**
 * Porta de saída: um provedor de agenda com login OAuth 2.0 (código de autorização + PKCE + refresh token). Hoje há
 * adaptadores para Google Calendar e Microsoft Graph; outro provedor é outro adaptador desta porta, sem mexer no
 * serviço. Falhas esperadas saem como {@code AgendaException} (RECONECTAR quando o token foi recusado, INDISPONIVEL
 * quando o provedor não respondeu).
 */
public interface ClienteDeAgenda {

    Provedor provedor();

    /** Para onde mandar o navegador da pessoa para ela autorizar o acesso à agenda. */
    String urlDeAutorizacao(AppOAuth app, String enderecoDeRetorno, String state, String desafioPkce);

    /** Troca o código da volta pelos tokens. */
    Tokens trocarCodigo(AppOAuth app, String enderecoDeRetorno, String codigo, String verificadorPkce);

    /** Pede um access token novo. {@code Tokens.refreshToken} vem preenchido só se o provedor trocou o refresh token. */
    Tokens renovar(AppOAuth app, String refreshToken);

    /** E-mail da conta conectada, para a pessoa saber qual agenda está ligada. */
    String conta(String accessToken);

    /** Eventos da agenda principal no intervalo, com as ocorrências de eventos recorrentes já expandidas. */
    List<EventoDeAgenda> eventos(String accessToken, Instant de, Instant ate, ZoneId fuso);

    /** Avisa o provedor que o acesso acabou, quando ele permite. Falha aqui não impede desconectar. */
    default void revogar(AppOAuth app, String refreshToken) {
    }

    /** O app OAuth da Performa no provedor (Configurações &gt; Integrações). */
    record AppOAuth(String clientId, String clientSecret, Map<String, String> parametros) {
    }

    record Tokens(String accessToken, String refreshToken, Instant expiraEm, String escopos) {
    }
}

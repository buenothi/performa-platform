package br.com.performacloud.platform.core.painel.internal.dominio;

import java.time.Instant;
import java.util.UUID;

/** A empresa entrou no estágio {@code para} em {@code em}. {@code de} é null na criação (entrada em Lead). */
public record MudancaDeEstagio(UUID empresaId, String de, String para, Instant em) {
}

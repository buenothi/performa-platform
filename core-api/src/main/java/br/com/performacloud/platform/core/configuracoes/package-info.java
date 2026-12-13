/**
 * Módulo Configurações: ajustes da plataforma que o time Performa mantém num lugar só (hoje, os dados da Performa
 * usados nos contratos). Os usuários do time ficam no Auth Server (ADR-0004), não aqui.
 * API pública: {@link ConfiguracoesDaPerforma}, {@link DadosDaPerforma}, {@link Integracoes} e {@link Segredos}. O resto fica
 * em {@code internal}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Configurações")
package br.com.performacloud.platform.core.configuracoes;

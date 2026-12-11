/**
 * Módulo Contratos: modelos de documento com variáveis (versionados), contratos com itens e condições, geração do
 * PDF e aceite pelo cliente. É o que transforma um cliente cadastrado em cliente ativo.
 * API pública: {@link Contratos} e os eventos deste pacote ({@link ContratoAtivado}, {@link StatusDoContratoAlterado}).
 * O resto fica em {@code internal}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Contratos")
package br.com.performacloud.platform.core.contratos;

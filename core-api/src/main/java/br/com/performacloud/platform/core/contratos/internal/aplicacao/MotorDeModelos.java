package br.com.performacloud.platform.core.contratos.internal.aplicacao;

import java.util.Map;
import java.util.Set;

/** Porta para o motor de modelos (Handlebars, ADR-0006). */
public interface MotorDeModelos {

    /**
     * Variáveis que o corpo usa, sem os nomes de helpers.
     *
     * @throws br.com.performacloud.platform.core.contratos.internal.dominio.ModeloInvalidoException se o corpo não
     *         compila ou usa construção proibida
     */
    Set<String> referencias(String corpo);

    /**
     * Preenche o modelo e devolve um documento HTML completo, saneado e com o CSS de impressão, pronto para a
     * pré-visualização e para o PDF.
     */
    String renderizar(String titulo, String corpo, Map<String, Object> dados);
}

package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.util.List;

/** O corpo do modelo não pode ser publicado (variável desconhecida, erro de sintaxe). */
public class ModeloInvalidoException extends RuntimeException {

    private final List<String> problemas;

    public ModeloInvalidoException(List<String> problemas) {
        super(String.join("; ", problemas));
        this.problemas = List.copyOf(problemas);
    }

    public List<String> problemas() {
        return problemas;
    }
}

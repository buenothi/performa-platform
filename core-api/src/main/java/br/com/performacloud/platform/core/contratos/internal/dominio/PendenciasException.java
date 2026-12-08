package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.util.List;

/** O contrato ainda não pode ser enviado: a lista diz o que falta. */
public class PendenciasException extends RuntimeException {

    private final List<String> pendencias;

    public PendenciasException(List<String> pendencias) {
        super("O contrato tem pendências: " + String.join("; ", pendencias));
        this.pendencias = List.copyOf(pendencias);
    }

    public List<String> pendencias() {
        return pendencias;
    }
}

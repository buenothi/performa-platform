package br.com.performacloud.platform.core.contatos;

import java.util.Set;
import java.util.UUID;

/**
 * Contato visto de fora do módulo. Papéis como texto (FOCAL, FINANCEIRO, TECNICO, SIGNATARIO, DECISOR).
 *
 * @param cpf só dígitos, ou {@code null}
 */
public record ResumoDoContato(UUID id, String nome, String cpf, String email, String cargo, Set<String> papeis) {

    public boolean tem(String papel) {
        return papeis.contains(papel);
    }
}

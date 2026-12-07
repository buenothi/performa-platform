package br.com.performacloud.platform.core.shared;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Papel → permissões finas ({@code modulo:acao}). O código de negócio só checa permissões
 * ({@code @PreAuthorize("hasAuthority('clientes:criar')")}), nunca nomes de papéis.
 *
 * <p>Provisório: o desenho prevê que o mapa venha dos {@code ModuleDescriptor} e seja aplicado no Auth Server.
 */
public final class Permissoes {

    public static final String CLIENTES_LER = "clientes:ler";
    public static final String CLIENTES_CRIAR = "clientes:criar";
    public static final String CLIENTES_EDITAR = "clientes:editar";
    public static final String CONTATOS_LER = "contatos:ler";
    public static final String CONTATOS_EDITAR = "contatos:editar";
    public static final String MINHA_EMPRESA_LER = "minha-empresa:ler";
    public static final String MINHA_EMPRESA_EDITAR = "minha-empresa:editar";
    public static final String AUDITORIA_LER = "auditoria:ler";

    private static final Map<String, Set<String>> POR_PAPEL = Map.of(
            "PERFORMA_ADMIN", Set.of(CLIENTES_LER, CLIENTES_CRIAR, CLIENTES_EDITAR, CONTATOS_LER, CONTATOS_EDITAR,
                    AUDITORIA_LER),
            "PERFORMA_COMERCIAL", Set.of(CLIENTES_LER, CLIENTES_CRIAR, CLIENTES_EDITAR, CONTATOS_LER, CONTATOS_EDITAR),
            "PERFORMA_FINANCEIRO", Set.of(CLIENTES_LER, CONTATOS_LER),
            "PERFORMA_JURIDICO", Set.of(CLIENTES_LER, CONTATOS_LER),
            "PERFORMA_TECNICO", Set.of(CLIENTES_LER, CONTATOS_LER),
            "CLIENTE_ADMIN", Set.of(MINHA_EMPRESA_LER, MINHA_EMPRESA_EDITAR),
            "CLIENTE_FINANCEIRO", Set.of(MINHA_EMPRESA_LER),
            "CLIENTE_LEITOR", Set.of(MINHA_EMPRESA_LER));

    private Permissoes() {
    }

    public static Set<String> de(Collection<String> papeis) {
        Set<String> permissoes = new TreeSet<>();
        papeis.forEach(p -> permissoes.addAll(POR_PAPEL.getOrDefault(p, Set.of())));
        return permissoes;
    }
}

package br.com.performacloud.platform.auth.usuarios;

import java.util.LinkedHashMap;
import java.util.Map;

/** Papéis que um usuário do time Performa pode ter. As permissões de cada um ficam na Core API ({@code Permissoes}). */
public final class PapeisDoTime {

    public static final String ADMIN = "PERFORMA_ADMIN";

    /** Papel → descrição curta, na ordem em que aparecem na tela. */
    public static final Map<String, String> TODOS;

    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(ADMIN, "Administrador: tudo, inclusive usuários e configurações");
        m.put("PERFORMA_COMERCIAL", "Comercial: empresas, contatos e contratos");
        m.put("PERFORMA_FINANCEIRO", "Financeiro: consulta empresas e contratos");
        m.put("PERFORMA_JURIDICO", "Jurídico: modelos de contrato");
        m.put("PERFORMA_TECNICO", "Técnico: consulta empresas e contratos");
        TODOS = java.util.Collections.unmodifiableMap(m);
    }

    private PapeisDoTime() {
    }
}

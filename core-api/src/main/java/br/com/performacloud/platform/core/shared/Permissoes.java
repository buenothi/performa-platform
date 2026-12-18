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
    /** Faturas (boletos) e notas fiscais da própria empresa, no Smart Cloud. */
    public static final String MINHA_EMPRESA_FINANCEIRO = "minha-empresa:financeiro";
    public static final String AUDITORIA_LER = "auditoria:ler";
    public static final String CONTRATOS_LER = "contratos:ler";
    public static final String CONTRATOS_EDITAR = "contratos:editar";
    public static final String CONTRATOS_ATIVAR = "contratos:ativar";
    public static final String CONTRATOS_ACEITAR = "contratos:aceitar";
    public static final String MODELOS_LER = "modelos:ler";
    public static final String MODELOS_EDITAR = "modelos:editar";
    public static final String CATALOGO_LER = "catalogo:ler";
    public static final String CATALOGO_EDITAR = "catalogo:editar";
    public static final String VENDAS_LER = "vendas:ler";
    public static final String VENDAS_EDITAR = "vendas:editar";
    public static final String CONFIGURACOES_LER = "configuracoes:ler";
    public static final String CONFIGURACOES_EDITAR = "configuracoes:editar";
    /** Conectar a própria agenda (Google, Outlook) e ver os eventos no Service Manager. Todo o time. */
    public static final String AGENDA_USAR = "agenda:usar";
    /** Agendar lembretes para si (WhatsApp, Slack, Teams). Todo o time. */
    public static final String LEMBRETES_USAR = "lembretes:usar";
    /** Usar o softphone do Service Manager (o ramal de cada um fica em Configurações &gt; Telefonia). */
    public static final String TELEFONIA_USAR = "telefonia:usar";
    /** Ver a receita no painel (aba Números). */
    public static final String PAINEL_FINANCEIRO = "painel:financeiro";
    /** Ver o financeiro: cobranças, despesas, lançamentos, adimplência e relatórios contábeis. */
    public static final String FINANCEIRO_LER = "financeiro:ler";
    /** Lançar, receber, pagar, cancelar e estornar. */
    public static final String FINANCEIRO_EDITAR = "financeiro:editar";
    /** Mexer no plano de contas e nas regras do faturamento. */
    public static final String FINANCEIRO_CONFIGURAR = "financeiro:configurar";
    /** Gerenciar os usuários do time Performa. A regra vale no Auth Server (papel PERFORMA_ADMIN); aqui serve à tela. */
    public static final String USUARIOS_GERENCIAR = "usuarios:gerenciar";

    private static final Map<String, Set<String>> POR_PAPEL = Map.of(
            "PERFORMA_ADMIN", Set.of(CLIENTES_LER, CLIENTES_CRIAR, CLIENTES_EDITAR, CONTATOS_LER, CONTATOS_EDITAR,
                    AUDITORIA_LER, CONTRATOS_LER, CONTRATOS_EDITAR, CONTRATOS_ATIVAR, MODELOS_LER, MODELOS_EDITAR,
                    CONFIGURACOES_LER, CONFIGURACOES_EDITAR, USUARIOS_GERENCIAR, CATALOGO_LER, CATALOGO_EDITAR, LEMBRETES_USAR, AGENDA_USAR, TELEFONIA_USAR,
                    VENDAS_LER, VENDAS_EDITAR, PAINEL_FINANCEIRO, FINANCEIRO_LER, FINANCEIRO_EDITAR,
                    FINANCEIRO_CONFIGURAR),
            "PERFORMA_COMERCIAL", Set.of(CLIENTES_LER, CLIENTES_CRIAR, CLIENTES_EDITAR, CONTATOS_LER, CONTATOS_EDITAR,
                    CONTRATOS_LER, CONTRATOS_EDITAR, MODELOS_LER, CATALOGO_LER, LEMBRETES_USAR, AGENDA_USAR, TELEFONIA_USAR,
                    VENDAS_LER, VENDAS_EDITAR),
            "PERFORMA_FINANCEIRO", Set.of(CLIENTES_LER, CONTATOS_LER, CONTRATOS_LER, CATALOGO_LER, LEMBRETES_USAR, AGENDA_USAR, TELEFONIA_USAR,
                    FINANCEIRO_LER, FINANCEIRO_EDITAR, FINANCEIRO_CONFIGURAR),
            "PERFORMA_JURIDICO", Set.of(CLIENTES_LER, CONTATOS_LER, CONTRATOS_LER, MODELOS_LER, MODELOS_EDITAR, LEMBRETES_USAR, AGENDA_USAR, TELEFONIA_USAR),
            "PERFORMA_TECNICO", Set.of(CLIENTES_LER, CONTATOS_LER, CONTRATOS_LER, CATALOGO_LER, LEMBRETES_USAR, AGENDA_USAR, TELEFONIA_USAR),
            "CLIENTE_ADMIN", Set.of(MINHA_EMPRESA_LER, MINHA_EMPRESA_EDITAR, CONTRATOS_ACEITAR,
                    MINHA_EMPRESA_FINANCEIRO),
            "CLIENTE_FINANCEIRO", Set.of(MINHA_EMPRESA_LER, MINHA_EMPRESA_FINANCEIRO),
            "CLIENTE_LEITOR", Set.of(MINHA_EMPRESA_LER));

    private Permissoes() {
    }

    public static Set<String> de(Collection<String> papeis) {
        Set<String> permissoes = new TreeSet<>();
        papeis.forEach(p -> permissoes.addAll(POR_PAPEL.getOrDefault(p, Set.of())));
        return permissoes;
    }
}

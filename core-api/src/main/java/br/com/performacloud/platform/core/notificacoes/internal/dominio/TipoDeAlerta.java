package br.com.performacloud.platform.core.notificacoes.internal.dominio;

/**
 * Alertas que o time pode ligar em Configurações &gt; Alertas. Os "por evento" saem na hora; os diários, na
 * verificação das 8h. {@code diasPadrao} só vale para os que dependem de um prazo.
 */
public enum TipoDeAlerta {

    CONTRATO_ENVIADO("Contrato enviado ao cliente", "Quando um contrato vai para o aceite do cliente.", false, null),
    CONTRATO_ACEITO("Cliente aceitou o contrato", "Quando o cliente aceita um contrato pelo Smart Cloud.", false, null),
    AJUSTES_PEDIDOS("Cliente pediu ajustes", "Quando o cliente devolve o contrato pedindo ajustes.", false, null),
    CONTRATO_ATIVADO("Contrato entrou em vigor", "Quando um contrato é ativado e a empresa vira cliente ativo.", false, null),
    LEAD_RECEBIDO("Lead novo pela captura", "Quando alguém preenche a página de captura ou chega por um anúncio, com quem ficou no rodízio.", false, null),
    EMPRESA_SUSPENSA_OU_ENCERRADA("Empresa suspensa ou encerrada", "Quando alguém suspende ou encerra uma empresa, com o motivo.", false, null),
    ACEITE_ATRASADO("Aceite atrasado", "Contrato esperando o aceite do cliente há mais dias que o limite.", true, 3),
    EMPRESA_PARADA("Empresa parada", "Empresa no ciclo sem nenhuma alteração há mais dias que o limite.", true, 14),
    RESUMO_DIARIO("Resumo do dia", "Às 8h, quantas empresas estão com o cliente e com o time, paradas e aguardando aceite.", true, null);

    private final String nome;
    private final String descricao;
    private final boolean diario;
    private final Integer diasPadrao;

    TipoDeAlerta(String nome, String descricao, boolean diario, Integer diasPadrao) {
        this.nome = nome;
        this.descricao = descricao;
        this.diario = diario;
        this.diasPadrao = diasPadrao;
    }

    public static TipoDeAlerta de(String valor) {
        for (TipoDeAlerta t : values()) {
            if (t.name().equalsIgnoreCase(valor) || t.name().replace('_', '-').equalsIgnoreCase(valor)) {
                return t;
            }
        }
        throw new AlertaDesconhecidoException(valor);
    }

    public boolean usaDias() { return diasPadrao != null; }
    public String nome() { return nome; }
    public String descricao() { return descricao; }
    public boolean diario() { return diario; }
    public Integer diasPadrao() { return diasPadrao; }
}

package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * As variáveis que um modelo pode usar, com origem no cadastro. Publicar um modelo com variável fora deste catálogo
 * é recusado. Variáveis {@code manual.*} são livres e preenchidas em cada contrato.
 */
public final class CatalogoDeVariaveis {

    public static final String PREFIXO_MANUAL = "manual.";
    public static final String LISTA_DE_ITENS = "itens";

    private static final List<Variavel> VARIAVEIS = List.of(
            new Variavel("empresa.razao_social", "Razão social (ou nome, se pessoa física)", "Empresa", true,
                    "Clínica Exemplo Ltda"),
            new Variavel("empresa.nome_fantasia", "Nome fantasia", "Empresa", false, "Clínica Exemplo"),
            new Variavel("empresa.documento", "CNPJ ou CPF, só dígitos (use {{documento empresa.documento}})",
                    "Empresa", true, "11222333000181"),
            new Variavel("empresa.tipo_pessoa", "PJ ou PF", "Empresa", true, "PJ"),
            new Variavel("empresa.inscricao_estadual", "Inscrição estadual", "Empresa", false, null),
            new Variavel("empresa.inscricao_municipal", "Inscrição municipal", "Empresa", false, "123456"),
            new Variavel("empresa.endereco.completo", "Endereço da sede em uma linha", "Empresa", true,
                    "Rua das Flores, 100, Centro, São Paulo/SP, CEP 01001-000"),
            new Variavel("empresa.endereco.logradouro", "Logradouro da sede", "Empresa", true, "Rua das Flores"),
            new Variavel("empresa.endereco.numero", "Número da sede", "Empresa", true, "100"),
            new Variavel("empresa.endereco.complemento", "Complemento da sede", "Empresa", false, null),
            new Variavel("empresa.endereco.bairro", "Bairro da sede", "Empresa", false, "Centro"),
            new Variavel("empresa.endereco.municipio", "Município da sede", "Empresa", true, "São Paulo"),
            new Variavel("empresa.endereco.uf", "UF da sede", "Empresa", true, "SP"),
            new Variavel("empresa.endereco.cep", "CEP da sede, só dígitos", "Empresa", true, "01001000"),
            new Variavel("signatario.nome", "Nome de quem assina pela empresa", "Signatário", true, "Carla Souza"),
            new Variavel("signatario.cpf", "CPF do signatário, só dígitos", "Signatário", false, "12345678909"),
            new Variavel("signatario.email", "E-mail do signatário", "Signatário", false, "carla@exemplo.com.br"),
            new Variavel("signatario.cargo", "Cargo do signatário", "Signatário", false, "Sócia administradora"),
            new Variavel("contrato.numero", "Número do contrato (PC-2026-0001)", "Contrato", true, "PC-2026-0001"),
            new Variavel("contrato.vigencia_inicio", "Início da vigência", "Contrato", true, LocalDate.of(2027, 1, 1)),
            new Variavel("contrato.vigencia_fim", "Fim da vigência (início + meses)", "Contrato", true,
                    LocalDate.of(2027, 12, 31)),
            new Variavel("contrato.vigencia_meses", "Vigência em meses", "Contrato", true, 12),
            new Variavel("contrato.renovacao_automatica", "Renova sozinho no fim da vigência (sim ou não)",
                    "Contrato", true, true),
            new Variavel("contrato.indice_reajuste", "Índice de reajuste anual (IPCA ou IGP-M)", "Contrato", true,
                    "IPCA"),
            new Variavel("contrato.aviso_previo_dias", "Aviso prévio para encerrar, em dias", "Contrato", true, 30),
            new Variavel("contrato.fidelidade_meses", "Fidelidade em meses (vazio se não houver)", "Contrato", false,
                    null),
            new Variavel("contrato.valor_mensal_total", "Soma mensal dos itens", "Contrato", true,
                    new BigDecimal("1250.00")),
            new Variavel("contrato.valor_implantacao_total", "Soma da implantação dos itens", "Contrato", true,
                    new BigDecimal("800.00")),
            new Variavel("performa.razao_social", "Razão social da Performa", "Performa", true, "Performa Cloud"),
            new Variavel("performa.documento", "CNPJ da Performa, só dígitos", "Performa", true, "11222333000181"),
            new Variavel("performa.endereco", "Endereço da Performa em uma linha", "Performa", true,
                    "São Paulo/SP"),
            new Variavel("hoje", "Data de geração do documento", "Documento", true, LocalDate.of(2026, 12, 8)));

    /** Campos de cada item, usados dentro de {@code {{#each itens}}}. */
    private static final List<Variavel> CAMPOS_DO_ITEM = List.of(
            new Variavel("descricao", "Descrição do item", LISTA_DE_ITENS, true, "Plano Essencial (por usuário)"),
            new Variavel("quantidade", "Quantidade", LISTA_DE_ITENS, true, 10),
            new Variavel("valor_unitario", "Valor mensal por unidade", LISTA_DE_ITENS, true, new BigDecimal("125.00")),
            new Variavel("valor_mensal", "Quantidade × valor unitário", LISTA_DE_ITENS, true,
                    new BigDecimal("1250.00")),
            new Variavel("valor_implantacao", "Valor de implantação do item", LISTA_DE_ITENS, false,
                    new BigDecimal("800.00")));

    /** Nomes que o Handlebars usa por conta própria. */
    private static final Set<String> PALAVRAS_DO_MOTOR = Set.of("this", "@index", "@first", "@last", "@key",
            "else");

    private CatalogoDeVariaveis() {
    }

    public static List<Variavel> variaveis() {
        return VARIAVEIS;
    }

    public static List<Variavel> camposDoItem() {
        return CAMPOS_DO_ITEM;
    }

    public static Optional<Variavel> buscar(String nome) {
        return VARIAVEIS.stream().filter(v -> v.nome().equals(nome)).findFirst();
    }

    public static boolean manual(String nome) {
        return nome.startsWith(PREFIXO_MANUAL) && nome.length() > PREFIXO_MANUAL.length()
                && nome.substring(PREFIXO_MANUAL.length()).matches("[a-z][a-z0-9_]*");
    }

    /** Referências que o catálogo não conhece, na ordem em que aparecem. */
    public static List<String> desconhecidas(Set<String> referencias) {
        Set<String> fora = new LinkedHashSet<>();
        for (String r : referencias) {
            if (!conhecida(r)) {
                fora.add(r);
            }
        }
        return List.copyOf(fora);
    }

    private static boolean conhecida(String r) {
        return PALAVRAS_DO_MOTOR.contains(r)
                || r.equals(LISTA_DE_ITENS)
                || manual(r)
                || buscar(r).isPresent()
                || CAMPOS_DO_ITEM.stream().anyMatch(c -> c.nome().equals(r) || ("this." + c.nome()).equals(r));
    }

    /** Dados de exemplo para pré-visualizar um modelo sem empresa, no mesmo formato da geração real. */
    public static Map<String, Object> exemplo() {
        Map<String, Object> raiz = new LinkedHashMap<>();
        for (Variavel v : VARIAVEIS) {
            colocar(raiz, v.nome(), v.exemplo());
        }
        Map<String, Object> item = new LinkedHashMap<>();
        CAMPOS_DO_ITEM.forEach(c -> item.put(c.nome(), c.exemplo()));
        raiz.put(LISTA_DE_ITENS, List.of(item));
        return raiz;
    }

    /** Põe {@code valor} no caminho com pontos ({@code a.b.c}), criando os mapas do meio. */
    @SuppressWarnings("unchecked")
    public static void colocar(Map<String, Object> raiz, String caminho, Object valor) {
        String[] partes = caminho.split("\\.");
        Map<String, Object> atual = raiz;
        for (int i = 0; i < partes.length - 1; i++) {
            atual = (Map<String, Object>) atual.computeIfAbsent(partes[i], k -> new LinkedHashMap<String, Object>());
        }
        atual.put(partes[partes.length - 1], valor);
    }

    /** Lê o valor no caminho com pontos; {@code null} se faltar algum pedaço. */
    public static Object ler(Map<String, Object> raiz, String caminho) {
        Object atual = raiz;
        for (String parte : caminho.split("\\.")) {
            if (!(atual instanceof Map<?, ?> mapa)) {
                return null;
            }
            atual = mapa.get(parte);
        }
        return atual;
    }
}

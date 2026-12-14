package br.com.performacloud.platform.core.clientes.internal.dominio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Agregado Empresa, sem dependência de framework. O id é também o {@code tenant_id}: cada empresa cliente é um
 * tenant. Os endereços fazem parte do agregado, no máximo um de cada tipo.
 *
 * <p>Como é guardada fica no adaptador de persistência; aqui só estão as regras.
 */
public final class Empresa {

    private final UUID id;
    private final TipoPessoa tipoPessoa;
    private final String documento;
    private String razaoSocial;
    private String nomeFantasia;
    private String inscricaoEstadual;
    private String inscricaoMunicipal;
    private Segmento segmento;
    private Porte porte;
    private Integer qtdUsuarios;
    private Origem origem;
    private Estagio estagio;
    /** Pessoa do time Performa que cuida da empresa (id do usuário no Auth Server); null quando ninguém. */
    private String responsavelId;
    private List<Endereco> enderecos = List.of();
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    private Empresa(UUID id, TipoPessoa tipoPessoa, String documento, Estagio estagio, Instant criadoEm,
                    String criadoPor, long versao) {
        this.id = Objects.requireNonNull(id);
        this.tipoPessoa = tipoPessoa;
        this.documento = documento;
        this.estagio = estagio;
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.versao = versao;
    }

    /** Empresa nova: começa como LEAD. */
    public static Empresa nova(UUID id, Documento documento, DadosCadastrais dados, String usuario, Instant agora) {
        Empresa e = new Empresa(id, documento.tipo(), documento.numero(), Estagio.LEAD, agora, usuario, 0);
        e.atualizar(dados, usuario, agora);
        return e;
    }

    /** Reconstrói uma empresa já guardada, sem revalidar (o que está gravado já passou pelas regras). */
    public static Empresa reconstituir(UUID id, TipoPessoa tipoPessoa, String documento, DadosCadastrais dados,
                                       Estagio estagio, String responsavelId, Instant criadoEm, String criadoPor,
                                       Instant atualizadoEm, String atualizadoPor, long versao) {
        Empresa e = new Empresa(id, tipoPessoa, documento, estagio, criadoEm, criadoPor, versao);
        e.aplicar(dados);
        e.responsavelId = responsavelId;
        e.atualizadoEm = atualizadoEm;
        e.atualizadoPor = atualizadoPor;
        return e;
    }

    /**
     * Substitui os dados cadastrais e os endereços. Endereço de um tipo que não vier na lista é removido.
     *
     * @return os nomes dos campos que mudaram, para a trilha de auditoria
     */
    public List<String> atualizar(DadosCadastrais d, String usuario, Instant agora) {
        if (d.razaoSocial() == null || d.razaoSocial().isBlank()) {
            throw new IllegalArgumentException("Razão social obrigatória");
        }
        if (d.qtdUsuarios() != null && d.qtdUsuarios() < 0) {
            throw new IllegalArgumentException("Quantidade de usuários não pode ser negativa");
        }
        Set<TipoEndereco> tipos = EnumSet.noneOf(TipoEndereco.class);
        for (Endereco endereco : d.enderecos()) {
            if (!tipos.add(endereco.tipo())) {
                throw new IllegalArgumentException("Só pode haver um endereço de cada tipo");
            }
        }
        DadosCadastrais antes = dados();
        aplicar(d);
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
        return camposAlterados(antes, dados());
    }

    public void moverPara(Estagio novo, String usuario, Instant agora) {
        if (novo == null) {
            throw new IllegalArgumentException("Informe o estágio");
        }
        this.estagio = novo;
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    /**
     * Troca a pessoa do time que cuida da empresa. Não mexe em {@code atualizadoEm}: atribuir alguém não é avanço no
     * ciclo, e o painel conta "parada há" a partir dessa data.
     *
     * @return se mudou
     */
    public boolean definirResponsavel(String novo) {
        String valor = novo == null || novo.isBlank() ? null : novo.strip();
        if (valor != null && valor.length() > 64) {
            throw new IllegalArgumentException("Responsável inválido");
        }
        if (Objects.equals(valor, responsavelId)) {
            return false;
        }
        this.responsavelId = valor;
        return true;
    }

    public DadosCadastrais dados() {
        return new DadosCadastrais(razaoSocial, nomeFantasia, inscricaoEstadual, inscricaoMunicipal, segmento, porte,
                qtdUsuarios, origem, enderecos);
    }

    private void aplicar(DadosCadastrais d) {
        this.razaoSocial = d.razaoSocial() == null ? null : d.razaoSocial().trim();
        this.nomeFantasia = opcional(d.nomeFantasia());
        this.inscricaoEstadual = opcional(d.inscricaoEstadual());
        this.inscricaoMunicipal = opcional(d.inscricaoMunicipal());
        this.segmento = d.segmento();
        this.porte = d.porte();
        this.qtdUsuarios = d.qtdUsuarios();
        this.origem = d.origem();
        // Ordem estável (SEDE, COBRANCA, ENTREGA) para a comparação de campos e para a resposta.
        this.enderecos = d.enderecos().stream().sorted(Comparator.comparing(Endereco::tipo)).toList();
    }

    private static List<String> camposAlterados(DadosCadastrais a, DadosCadastrais b) {
        Map<String, Function<DadosCadastrais, Object>> campos = new LinkedHashMap<>();
        campos.put("razaoSocial", DadosCadastrais::razaoSocial);
        campos.put("nomeFantasia", DadosCadastrais::nomeFantasia);
        campos.put("inscricaoEstadual", DadosCadastrais::inscricaoEstadual);
        campos.put("inscricaoMunicipal", DadosCadastrais::inscricaoMunicipal);
        campos.put("segmento", DadosCadastrais::segmento);
        campos.put("porte", DadosCadastrais::porte);
        campos.put("qtdUsuarios", DadosCadastrais::qtdUsuarios);
        campos.put("origem", DadosCadastrais::origem);
        campos.put("enderecos", DadosCadastrais::enderecos);
        List<String> alterados = new ArrayList<>();
        campos.forEach((campo, valor) -> {
            if (!Objects.equals(valor.apply(a), valor.apply(b))) {
                alterados.add(campo);
            }
        });
        return alterados;
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    public UUID id() { return id; }
    public TipoPessoa tipoPessoa() { return tipoPessoa; }
    public String documento() { return documento; }
    public String razaoSocial() { return razaoSocial; }
    public String nomeFantasia() { return nomeFantasia; }
    public String inscricaoEstadual() { return inscricaoEstadual; }
    public String inscricaoMunicipal() { return inscricaoMunicipal; }
    public Segmento segmento() { return segmento; }
    public Porte porte() { return porte; }
    public Integer qtdUsuarios() { return qtdUsuarios; }
    public Origem origem() { return origem; }
    public Estagio estagio() { return estagio; }
    public String responsavelId() { return responsavelId; }
    /** Endereços na ordem SEDE, COBRANCA, ENTREGA. */
    public List<Endereco> enderecos() { return enderecos; }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    /** Versão lida do armazenamento; a nova versão vem do repositório depois de salvar. */
    public long versao() { return versao; }
}

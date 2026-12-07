package br.com.performacloud.platform.core.clientes.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.hibernate.annotations.OptimisticLock;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import br.com.performacloud.platform.core.clientes.internal.Endereco.DadosEndereco;

/**
 * Agregado Empresa. O id é também o {@code tenant_id}: cada empresa cliente é um tenant.
 * Os endereços fazem parte do agregado.
 */
@Entity
@Table(schema = "clientes", name = "empresa")
public class Empresa {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_pessoa", nullable = false)
    private TipoPessoa tipoPessoa;

    @Column(nullable = false, unique = true, updatable = false)
    private String documento;

    @Column(name = "razao_social", nullable = false)
    private String razaoSocial;

    @Column(name = "nome_fantasia")
    private String nomeFantasia;

    @Column(name = "inscricao_estadual")
    private String inscricaoEstadual;

    @Column(name = "inscricao_municipal")
    private String inscricaoMunicipal;

    @Enumerated(EnumType.STRING)
    private Segmento segmento;

    @Enumerated(EnumType.STRING)
    private Porte porte;

    @Column(name = "qtd_usuarios")
    private Integer qtdUsuarios;

    @Enumerated(EnumType.STRING)
    private Origem origem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estagio estagio;

    // A versão já sobe porque atualizado_em muda em toda alteração; a coleção não precisa incrementar de novo.
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @OptimisticLock(excluded = true)
    @JoinColumn(name = "empresa_id", insertable = false, updatable = false)
    private List<Endereco> enderecos = new ArrayList<>();

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "criado_por", nullable = false, updatable = false)
    private String criadoPor;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Column(name = "atualizado_por", nullable = false)
    private String atualizadoPor;

    @Version
    private long versao;

    protected Empresa() {
        // JPA
    }

    static Empresa nova(UUID id, Documento documento, DadosCadastrais dados, String usuario, Instant agora) {
        Empresa e = new Empresa();
        e.id = id;
        e.tenantId = id;
        e.tipoPessoa = documento.tipo();
        e.documento = documento.numero();
        e.estagio = Estagio.LEAD;
        e.criadoEm = agora;
        e.criadoPor = usuario;
        e.atualizar(dados, usuario, agora);
        return e;
    }

    /**
     * Substitui os dados cadastrais e os endereços. Endereço de um tipo que não vier na lista é removido.
     *
     * @return os nomes dos campos que mudaram, para a trilha de auditoria
     */
    List<String> atualizar(DadosCadastrais d, String usuario, Instant agora) {
        if (d.razaoSocial() == null || d.razaoSocial().isBlank()) {
            throw new IllegalArgumentException("Razão social obrigatória");
        }
        if (d.qtdUsuarios() != null && d.qtdUsuarios() < 0) {
            throw new IllegalArgumentException("Quantidade de usuários não pode ser negativa");
        }
        DadosCadastrais antes = dados();
        this.razaoSocial = d.razaoSocial().trim();
        this.nomeFantasia = opcional(d.nomeFantasia());
        this.inscricaoEstadual = opcional(d.inscricaoEstadual());
        this.inscricaoMunicipal = opcional(d.inscricaoMunicipal());
        this.segmento = d.segmento();
        this.porte = d.porte();
        this.qtdUsuarios = d.qtdUsuarios();
        this.origem = d.origem();
        substituirEnderecos(d.enderecos() == null ? List.of() : d.enderecos());
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
        return camposAlterados(antes, dados());
    }

    void moverPara(Estagio novo, String usuario, Instant agora) {
        this.estagio = novo;
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    private void substituirEnderecos(List<DadosEndereco> novos) {
        Map<TipoEndereco, DadosEndereco> porTipo = new EnumMap<>(TipoEndereco.class);
        for (DadosEndereco n : novos) {
            if (n.tipo() == null) {
                throw new IllegalArgumentException("Tipo do endereço obrigatório");
            }
            if (porTipo.put(n.tipo(), n) != null) {
                throw new IllegalArgumentException("Só pode haver um endereço de cada tipo");
            }
        }
        // Atualiza no lugar quando o tipo já existe, para não violar o único (empresa, tipo) na ordem do flush.
        enderecos.removeIf(e -> !porTipo.containsKey(e.getTipo()));
        for (Endereco existente : enderecos) {
            existente.atualizar(porTipo.remove(existente.getTipo()));
        }
        porTipo.values().forEach(n -> enderecos.add(Endereco.novo(UUID.randomUUID(), id, n)));
    }

    DadosCadastrais dados() {
        return new DadosCadastrais(razaoSocial, nomeFantasia, inscricaoEstadual, inscricaoMunicipal, segmento, porte,
                qtdUsuarios, origem, getEnderecos());
    }

    private static List<String> camposAlterados(DadosCadastrais a, DadosCadastrais b) {
        List<String> campos = new ArrayList<>();
        Map<String, Function<DadosCadastrais, Object>> getters = new java.util.LinkedHashMap<>();
        getters.put("razaoSocial", DadosCadastrais::razaoSocial);
        getters.put("nomeFantasia", DadosCadastrais::nomeFantasia);
        getters.put("inscricaoEstadual", DadosCadastrais::inscricaoEstadual);
        getters.put("inscricaoMunicipal", DadosCadastrais::inscricaoMunicipal);
        getters.put("segmento", DadosCadastrais::segmento);
        getters.put("porte", DadosCadastrais::porte);
        getters.put("qtdUsuarios", DadosCadastrais::qtdUsuarios);
        getters.put("origem", DadosCadastrais::origem);
        getters.put("enderecos", DadosCadastrais::enderecos);
        getters.forEach((campo, g) -> {
            if (!Objects.equals(g.apply(a), g.apply(b))) {
                campos.add(campo);
            }
        });
        return campos;
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public TipoPessoa getTipoPessoa() { return tipoPessoa; }
    public String getDocumento() { return documento; }
    public String getRazaoSocial() { return razaoSocial; }
    public String getNomeFantasia() { return nomeFantasia; }
    public String getInscricaoEstadual() { return inscricaoEstadual; }
    public String getInscricaoMunicipal() { return inscricaoMunicipal; }
    public Segmento getSegmento() { return segmento; }
    public Porte getPorte() { return porte; }
    public Integer getQtdUsuarios() { return qtdUsuarios; }
    public Origem getOrigem() { return origem; }
    public Estagio getEstagio() { return estagio; }
    public Instant getCriadoEm() { return criadoEm; }
    public Instant getAtualizadoEm() { return atualizadoEm; }
    public long getVersao() { return versao; }

    /** Endereços na ordem SEDE, COBRANCA, ENTREGA. */
    public List<DadosEndereco> getEnderecos() {
        return enderecos.stream()
                .sorted(Comparator.comparing(Endereco::getTipo))
                .map(Endereco::dados)
                .toList();
    }

    /** Dados que o cadastro aceita mudar (o documento não muda depois de criado). */
    record DadosCadastrais(String razaoSocial, String nomeFantasia, String inscricaoEstadual, String inscricaoMunicipal,
                           Segmento segmento, Porte porte, Integer qtdUsuarios, Origem origem,
                           List<DadosEndereco> enderecos) {
    }
}

package br.com.performacloud.platform.core.clientes.internal;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Agregado Empresa. O id é também o {@code tenant_id}: cada empresa cliente é um tenant.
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

    @Enumerated(EnumType.STRING)
    private Segmento segmento;

    @Column(name = "qtd_usuarios")
    private Integer qtdUsuarios;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Estagio estagio;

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

    static Empresa nova(UUID id, Documento documento, String razaoSocial, String nomeFantasia, Segmento segmento,
                        Integer qtdUsuarios, String usuario, Instant agora) {
        Empresa e = new Empresa();
        e.id = id;
        e.tenantId = id;
        e.tipoPessoa = documento.tipo();
        e.documento = documento.numero();
        e.estagio = Estagio.LEAD;
        e.criadoEm = agora;
        e.criadoPor = usuario;
        e.atualizar(razaoSocial, nomeFantasia, segmento, qtdUsuarios, usuario, agora);
        return e;
    }

    void atualizar(String razaoSocial, String nomeFantasia, Segmento segmento, Integer qtdUsuarios, String usuario,
                   Instant agora) {
        if (razaoSocial == null || razaoSocial.isBlank()) {
            throw new IllegalArgumentException("Razão social obrigatória");
        }
        if (qtdUsuarios != null && qtdUsuarios < 0) {
            throw new IllegalArgumentException("Quantidade de usuários não pode ser negativa");
        }
        this.razaoSocial = razaoSocial.trim();
        this.nomeFantasia = nomeFantasia == null || nomeFantasia.isBlank() ? null : nomeFantasia.trim();
        this.segmento = segmento;
        this.qtdUsuarios = qtdUsuarios;
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    void moverPara(Estagio novo, String usuario, Instant agora) {
        this.estagio = novo;
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public TipoPessoa getTipoPessoa() { return tipoPessoa; }
    public String getDocumento() { return documento; }
    public String getRazaoSocial() { return razaoSocial; }
    public String getNomeFantasia() { return nomeFantasia; }
    public Segmento getSegmento() { return segmento; }
    public Integer getQtdUsuarios() { return qtdUsuarios; }
    public Estagio getEstagio() { return estagio; }
    public Instant getCriadoEm() { return criadoEm; }
    public Instant getAtualizadoEm() { return atualizadoEm; }
    public long getVersao() { return versao; }
}

package br.com.performacloud.platform.core.clientes.internal.adaptadores.persistencia;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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

import br.com.performacloud.platform.core.clientes.internal.dominio.DadosCadastrais;
import br.com.performacloud.platform.core.clientes.internal.dominio.Empresa;
import br.com.performacloud.platform.core.clientes.internal.dominio.Endereco;
import br.com.performacloud.platform.core.clientes.internal.dominio.Estagio;
import br.com.performacloud.platform.core.clientes.internal.dominio.Origem;
import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;
import br.com.performacloud.platform.core.clientes.internal.dominio.Segmento;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoEndereco;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoPessoa;

/** Linha de {@code clientes.empresa}. Só existe neste adaptador: o domínio é {@link Empresa}. */
@Entity
@Table(schema = "clientes", name = "empresa")
class EmpresaEntity {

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

    @Column(name = "responsavel_id")
    private String responsavelId;

    // A versão já sobe porque atualizado_em muda em toda alteração; a coleção não precisa incrementar de novo.
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @OptimisticLock(excluded = true)
    @JoinColumn(name = "empresa_id", insertable = false, updatable = false)
    private List<EnderecoEntity> enderecos = new ArrayList<>();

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

    protected EmpresaEntity() {
        // JPA
    }

    static EmpresaEntity nova(Empresa empresa) {
        EmpresaEntity e = new EmpresaEntity();
        e.id = empresa.id();
        e.tenantId = empresa.id();
        e.tipoPessoa = empresa.tipoPessoa();
        e.documento = empresa.documento();
        e.criadoEm = empresa.criadoEm();
        e.criadoPor = empresa.criadoPor();
        e.copiar(empresa);
        return e;
    }

    /** Copia o estado do domínio. Endereços são casados pelo tipo e atualizados no lugar. */
    void copiar(Empresa empresa) {
        this.razaoSocial = empresa.razaoSocial();
        this.nomeFantasia = empresa.nomeFantasia();
        this.inscricaoEstadual = empresa.inscricaoEstadual();
        this.inscricaoMunicipal = empresa.inscricaoMunicipal();
        this.segmento = empresa.segmento();
        this.porte = empresa.porte();
        this.qtdUsuarios = empresa.qtdUsuarios();
        this.origem = empresa.origem();
        this.estagio = empresa.estagio();
        this.responsavelId = empresa.responsavelId();
        this.atualizadoEm = empresa.atualizadoEm();
        this.atualizadoPor = empresa.atualizadoPor();
        sincronizarEnderecos(empresa.enderecos());
    }

    private void sincronizarEnderecos(List<Endereco> novos) {
        Map<TipoEndereco, Endereco> porTipo = new EnumMap<>(TipoEndereco.class);
        novos.forEach(n -> porTipo.put(n.tipo(), n));
        // Atualiza no lugar quando o tipo já existe, para não violar o único (empresa, tipo) na ordem do flush.
        enderecos.removeIf(e -> !porTipo.containsKey(e.tipo()));
        for (EnderecoEntity existente : enderecos) {
            existente.copiar(porTipo.remove(existente.tipo()));
        }
        porTipo.values().forEach(n -> enderecos.add(EnderecoEntity.novo(id, n)));
    }

    Empresa paraDominio() {
        DadosCadastrais dados = new DadosCadastrais(razaoSocial, nomeFantasia, inscricaoEstadual, inscricaoMunicipal,
                segmento, porte, qtdUsuarios, origem, enderecos.stream().map(EnderecoEntity::paraDominio).toList());
        return Empresa.reconstituir(id, tipoPessoa, documento, dados, estagio, responsavelId, criadoEm, criadoPor, atualizadoEm,
                atualizadoPor, versao);
    }

    long versao() {
        return versao;
    }
}

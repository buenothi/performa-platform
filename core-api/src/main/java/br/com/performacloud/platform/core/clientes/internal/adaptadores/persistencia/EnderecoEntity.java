package br.com.performacloud.platform.core.clientes.internal.adaptadores.persistencia;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import br.com.performacloud.platform.core.clientes.internal.dominio.Endereco;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoEndereco;

/** Linha de {@code clientes.endereco}. O domínio não conhece o id: o endereço é identificado pelo tipo. */
@Entity
@Table(schema = "clientes", name = "endereco")
class EnderecoEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private UUID empresaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TipoEndereco tipo;

    @Column(nullable = false)
    private String cep;

    @Column(nullable = false)
    private String logradouro;

    @Column(nullable = false)
    private String numero;

    private String complemento;

    private String bairro;

    @Column(nullable = false)
    private String municipio;

    @Column(name = "codigo_ibge")
    private String codigoIbge;

    @Column(nullable = false)
    private String uf;

    protected EnderecoEntity() {
        // JPA
    }

    static EnderecoEntity novo(UUID empresaId, Endereco endereco) {
        EnderecoEntity e = new EnderecoEntity();
        e.id = UUID.randomUUID();
        e.empresaId = empresaId;
        e.tenantId = empresaId;
        e.tipo = endereco.tipo();
        e.copiar(endereco);
        return e;
    }

    void copiar(Endereco d) {
        this.cep = d.cep();
        this.logradouro = d.logradouro();
        this.numero = d.numero();
        this.complemento = d.complemento();
        this.bairro = d.bairro();
        this.municipio = d.municipio();
        this.codigoIbge = d.codigoIbge();
        this.uf = d.uf();
    }

    Endereco paraDominio() {
        return new Endereco(tipo, cep, logradouro, numero, complemento, bairro, municipio, codigoIbge, uf);
    }

    TipoEndereco tipo() {
        return tipo;
    }
}

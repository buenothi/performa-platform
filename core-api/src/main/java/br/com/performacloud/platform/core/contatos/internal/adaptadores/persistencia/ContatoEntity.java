package br.com.performacloud.platform.core.contatos.internal.adaptadores.persistencia;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import br.com.performacloud.platform.core.contatos.internal.dominio.Contato;
import br.com.performacloud.platform.core.contatos.internal.dominio.PapelContato;

/** Linha de {@code contatos.contato}. Só existe neste adaptador: o domínio é {@link Contato}. */
@Entity
@Table(schema = "contatos", name = "contato")
class ContatoEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private UUID empresaId;

    @Column(nullable = false)
    private String nome;

    private String cpf;

    private String email;

    private String telefone;

    private String whatsapp;

    private String cargo;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "varchar(20)[]")
    private String[] papeis = new String[0];

    @Column(name = "usuario_id")
    private String usuarioId;

    @Column(name = "consentimento_comunicacao_em")
    private Instant consentimentoComunicacaoEm;

    @Column(name = "excluido_em")
    private Instant excluidoEm;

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

    protected ContatoEntity() {
        // JPA
    }

    static ContatoEntity novo(Contato contato) {
        ContatoEntity e = new ContatoEntity();
        e.id = contato.id();
        e.empresaId = contato.empresaId();
        e.tenantId = contato.empresaId();
        e.criadoEm = contato.criadoEm();
        e.criadoPor = contato.criadoPor();
        e.copiar(contato);
        return e;
    }

    void copiar(Contato c) {
        this.nome = c.nome();
        this.cpf = c.cpf();
        this.email = c.email();
        this.telefone = c.telefone();
        this.whatsapp = c.whatsapp();
        this.cargo = c.cargo();
        this.papeis = c.nomesDosPapeis().toArray(String[]::new);
        this.usuarioId = c.usuarioId();
        this.consentimentoComunicacaoEm = c.consentimentoComunicacaoEm();
        this.excluidoEm = c.excluidoEm();
        this.atualizadoEm = c.atualizadoEm();
        this.atualizadoPor = c.atualizadoPor();
    }

    Contato paraDominio() {
        Set<PapelContato> p = EnumSet.noneOf(PapelContato.class);
        Arrays.stream(papeis).map(PapelContato::valueOf).forEach(p::add);
        return Contato.reconstituir(id, empresaId, nome, cpf, email, telefone, whatsapp, cargo, p, usuarioId,
                consentimentoComunicacaoEm, excluidoEm, criadoEm, criadoPor, atualizadoEm, atualizadoPor, versao);
    }

    long versao() {
        return versao;
    }
}

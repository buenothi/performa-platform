package br.com.performacloud.platform.core.clientes.internal;

import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Endereço da empresa. Parte do agregado {@link Empresa}: só muda por ela. */
@Entity
@Table(schema = "clientes", name = "endereco")
public class Endereco {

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

    protected Endereco() {
        // JPA
    }

    static Endereco novo(UUID id, UUID empresaId, DadosEndereco dados) {
        Endereco e = new Endereco();
        e.id = id;
        e.empresaId = empresaId;
        e.tenantId = empresaId;
        e.tipo = dados.tipo();
        e.atualizar(dados);
        return e;
    }

    void atualizar(DadosEndereco d) {
        String cepDigitos = digitos(d.cep());
        if (cepDigitos.length() != 8) {
            throw new IllegalArgumentException("CEP deve ter 8 dígitos");
        }
        String ibge = digitos(d.codigoIbge());
        if (!ibge.isEmpty() && ibge.length() != 7) {
            throw new IllegalArgumentException("Código IBGE do município deve ter 7 dígitos");
        }
        String ufNormalizada = obrigatorio(d.uf(), "UF").toUpperCase(Locale.ROOT);
        if (!ufNormalizada.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("UF inválida");
        }
        this.cep = cepDigitos;
        this.logradouro = obrigatorio(d.logradouro(), "Logradouro");
        this.numero = obrigatorio(d.numero(), "Número");
        this.complemento = opcional(d.complemento());
        this.bairro = opcional(d.bairro());
        this.municipio = obrigatorio(d.municipio(), "Município");
        this.codigoIbge = ibge.isEmpty() ? null : ibge;
        this.uf = ufNormalizada;
    }

    DadosEndereco dados() {
        return new DadosEndereco(tipo, cep, logradouro, numero, complemento, bairro, municipio, codigoIbge, uf);
    }

    TipoEndereco getTipo() { return tipo; }
    String getCodigoIbge() { return codigoIbge; }

    private static String digitos(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }

    private static String obrigatorio(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(campo + " obrigatório no endereço");
        }
        return valor.trim();
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    /** Dados de um endereço, de entrada e de saída. */
    public record DadosEndereco(TipoEndereco tipo, String cep, String logradouro, String numero, String complemento,
                                String bairro, String municipio, String codigoIbge, String uf) {
    }
}

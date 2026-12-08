package br.com.performacloud.platform.core.catalogo.internal.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Serviço do catálogo. Não se apaga: sai das listas ao ser desativado, para não quebrar contratos antigos. */
public final class Servico {

    public enum Cobranca { MENSAL, POR_USUARIO }

    private final UUID id;
    private String codigo;
    private String nome;
    private String descricao;
    private Cobranca cobranca;
    private BigDecimal valorMensal;
    private BigDecimal valorImplantacao;
    private boolean ativo;
    private int ordem;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    public record Dados(String codigo, String nome, String descricao, Cobranca cobranca, BigDecimal valorMensal,
                        BigDecimal valorImplantacao, boolean ativo, int ordem) {
    }

    public Servico(UUID id, Dados dados, Instant atualizadoEm, String atualizadoPor, long versao) {
        this.id = id;
        this.versao = versao;
        aplicar(dados, atualizadoEm, atualizadoPor);
    }

    public void atualizar(Dados dados, String usuario, Instant agora) {
        aplicar(dados, agora, usuario);
    }

    private void aplicar(Dados d, Instant agora, String usuario) {
        this.codigo = codigo(d.codigo());
        this.nome = texto(d.nome(), "Informe o nome do serviço", 150, true);
        this.descricao = texto(d.descricao(), "Descrição", 500, false);
        if (d.cobranca() == null) {
            throw new IllegalArgumentException("Informe como o serviço é cobrado");
        }
        this.cobranca = d.cobranca();
        this.valorMensal = valor(d.valorMensal(), "valor mensal");
        this.valorImplantacao = valor(d.valorImplantacao() == null ? BigDecimal.ZERO : d.valorImplantacao(), "valor de implantação");
        this.ativo = d.ativo();
        this.ordem = Math.max(0, d.ordem());
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    static String codigo(String valor) {
        String v = valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
        if (!v.matches("[a-z][a-z0-9_]{1,59}")) {
            throw new IllegalArgumentException("Código inválido: use letras minúsculas, números e _ (ex.: whatsapp_oficial)");
        }
        return v;
    }

    private static String texto(String valor, String campo, int maximo, boolean obrigatorio) {
        if (valor == null || valor.isBlank()) {
            if (obrigatorio) {
                throw new IllegalArgumentException(campo);
            }
            return null;
        }
        String v = valor.trim();
        if (v.length() > maximo) {
            throw new IllegalArgumentException(campo + " passa de " + maximo + " caracteres");
        }
        return v;
    }

    private static BigDecimal valor(BigDecimal v, String campo) {
        if (v == null) {
            throw new IllegalArgumentException("Informe o " + campo);
        }
        if (v.signum() < 0) {
            throw new IllegalArgumentException("O " + campo + " não pode ser negativo");
        }
        return v.setScale(2, RoundingMode.HALF_EVEN);
    }

    public UUID id() { return id; }
    public String codigo() { return codigo; }
    public String nome() { return nome; }
    public String descricao() { return descricao; }
    public Cobranca cobranca() { return cobranca; }
    public BigDecimal valorMensal() { return valorMensal; }
    public BigDecimal valorImplantacao() { return valorImplantacao; }
    public boolean ativo() { return ativo; }
    public int ordem() { return ordem; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }
}

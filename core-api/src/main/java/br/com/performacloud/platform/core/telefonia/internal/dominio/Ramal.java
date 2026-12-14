package br.com.performacloud.platform.core.telefonia.internal.dominio;

import java.time.Instant;

/**
 * Ramal de uma pessoa do time na central em nuvem. A pessoa é o {@code sub} do token (usuário do Auth Server). A senha
 * SIP chega aqui já cifrada: o domínio só sabe se ela existe.
 */
public final class Ramal {

    private final String usuarioId;
    private String numero;
    private String usuarioSip;
    private String nomeExibicao;
    private String senhaCifrada;
    private boolean ativo;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    /**
     * @param usuarioSip usuário de autenticação na central; vazio usa o próprio número
     * @param nomeExibicao nome que o outro lado vê na chamada interna; vazio usa o nome da pessoa
     */
    public record Dados(String numero, String usuarioSip, String nomeExibicao, boolean ativo) {
    }

    public Ramal(String usuarioId, Dados dados, String senhaCifrada, Instant atualizadoEm, String atualizadoPor, long versao) {
        if (usuarioId == null || usuarioId.isBlank() || usuarioId.length() > 64) {
            throw new IllegalArgumentException("Pessoa do time inválida");
        }
        this.usuarioId = usuarioId;
        this.versao = versao;
        this.senhaCifrada = senhaCifrada;
        aplicar(dados, atualizadoEm, atualizadoPor);
    }

    public void atualizar(Dados dados, String usuario, Instant agora) {
        aplicar(dados, agora, usuario);
    }

    /** Troca a senha (já cifrada). {@code null} mantém a atual. */
    public void trocarSenha(String cifrada) {
        if (cifrada != null) {
            this.senhaCifrada = cifrada;
        }
    }

    private void aplicar(Dados d, Instant agora, String usuario) {
        this.numero = numero(d.numero());
        this.usuarioSip = usuarioSip(d.usuarioSip(), this.numero);
        this.nomeExibicao = nomeExibicao(d.nomeExibicao());
        this.ativo = d.ativo();
        if (ativo && senhaCifrada == null) {
            throw new IllegalArgumentException("Informe a senha do ramal para ativá-lo");
        }
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    static String numero(String valor) {
        String v = valor == null ? "" : valor.trim();
        if (!v.matches("\\d{2,10}")) {
            throw new IllegalArgumentException("Ramal inválido: use de 2 a 10 dígitos (ex.: 2001)");
        }
        return v;
    }

    static String usuarioSip(String valor, String numero) {
        if (valor == null || valor.isBlank()) {
            return numero;
        }
        String v = valor.trim();
        if (!v.matches("[A-Za-z0-9._+\\-]{1,64}")) {
            throw new IllegalArgumentException("Usuário SIP inválido: use letras, números, ponto, hífen, + ou _ (até 64)");
        }
        return v;
    }

    static String nomeExibicao(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        if (v.length() > 60 || v.matches(".*[\"<>\\r\\n].*")) {
            throw new IllegalArgumentException("Nome de exibição inválido: até 60 caracteres, sem aspas nem < >");
        }
        return v;
    }

    /** Contexto da cifra da senha: um texto cifrado copiado de outro ramal não abre aqui. */
    public String contextoDaSenha() {
        return "TELEFONIA.ramal." + usuarioId;
    }

    public boolean temSenha() {
        return senhaCifrada != null;
    }

    public String usuarioId() { return usuarioId; }
    public String numero() { return numero; }
    public String usuarioSip() { return usuarioSip; }
    public String nomeExibicao() { return nomeExibicao; }
    public String senhaCifrada() { return senhaCifrada; }
    public boolean ativo() { return ativo; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }
}

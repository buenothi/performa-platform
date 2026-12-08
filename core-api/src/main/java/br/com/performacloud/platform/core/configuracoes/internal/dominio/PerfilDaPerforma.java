package br.com.performacloud.platform.core.configuracoes.internal.dominio;

import java.time.Instant;
import java.util.Locale;

/**
 * Cadastro da Performa mantido em Configurações. Uma linha só; {@code versao} protege de duas pessoas salvando ao
 * mesmo tempo. {@code atualizadoEm} nulo quer dizer que ainda não foi salvo (valores vindos da configuração).
 */
public final class PerfilDaPerforma {

    private final String razaoSocial;
    private final String nomeFantasia;
    private final String cnpj;
    private final String endereco;
    private final String email;
    private final String telefone;
    private final String site;
    private final long versao;
    private final Instant atualizadoEm;
    private final String atualizadoPor;

    public PerfilDaPerforma(Dados dados, long versao, Instant atualizadoEm, String atualizadoPor) {
        this.razaoSocial = obrigatorio(dados.razaoSocial(), "Informe a razão social", 200);
        this.nomeFantasia = opcional(dados.nomeFantasia(), "Nome fantasia", 200);
        this.cnpj = cnpj(dados.cnpj());
        this.endereco = opcional(dados.endereco(), "Endereço", 400);
        this.email = email(dados.email());
        this.telefone = telefone(dados.telefone());
        this.site = opcional(dados.site(), "Site", 200);
        this.versao = versao;
        this.atualizadoEm = atualizadoEm;
        this.atualizadoPor = atualizadoPor;
    }

    /** O que o time edita na tela. */
    public record Dados(String razaoSocial, String nomeFantasia, String cnpj, String endereco, String email,
                        String telefone, String site) {
    }

    /**
     * Valores de partida vindos da configuração, ainda não salvos. Não valida: um CNPJ mal digitado no .env não pode
     * derrubar a tela que serve justamente para corrigi-lo.
     */
    public static PerfilDaPerforma inicial(Dados dados) {
        return new PerfilDaPerforma(dados);
    }

    private PerfilDaPerforma(Dados d) {
        this.razaoSocial = vazioViraNulo(d.razaoSocial());
        this.nomeFantasia = vazioViraNulo(d.nomeFantasia());
        this.cnpj = d.cnpj() == null ? null : vazioViraNulo(d.cnpj().replaceAll("\\D", ""));
        this.endereco = vazioViraNulo(d.endereco());
        this.email = vazioViraNulo(d.email());
        this.telefone = vazioViraNulo(d.telefone());
        this.site = vazioViraNulo(d.site());
        this.versao = 0;
        this.atualizadoEm = null;
        this.atualizadoPor = null;
    }

    private static String vazioViraNulo(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    public Dados dados() {
        return new Dados(razaoSocial, nomeFantasia, cnpj, endereco, email, telefone, site);
    }

    public PerfilDaPerforma comDados(Dados novos, String usuario, Instant agora) {
        return new PerfilDaPerforma(novos, versao, agora, usuario);
    }

    public boolean salvo() {
        return atualizadoEm != null;
    }

    private static String obrigatorio(String valor, String mensagem, int maximo) {
        String v = opcional(valor, mensagem, maximo);
        if (v == null) {
            throw new IllegalArgumentException(mensagem);
        }
        return v;
    }

    private static String opcional(String valor, String campo, int maximo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        if (v.length() > maximo) {
            throw new IllegalArgumentException(campo + " passa de " + maximo + " caracteres");
        }
        return v;
    }

    static String cnpj(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String d = valor.replaceAll("\\D", "");
        if (d.length() != 14 || d.chars().distinct().count() == 1 || !digitosOk(d)) {
            throw new IllegalArgumentException("CNPJ inválido");
        }
        return d;
    }

    private static boolean digitosOk(String d) {
        return d.charAt(12) - '0' == digito(d, 12) && d.charAt(13) - '0' == digito(d, 13);
    }

    private static int digito(String d, int n) {
        int[] pesos = n == 12 ? new int[] {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2} : new int[] {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int soma = 0;
        for (int i = 0; i < n; i++) {
            soma += (d.charAt(i) - '0') * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    private static String email(String valor) {
        String v = opcional(valor, "E-mail", 320);
        if (v == null) {
            return null;
        }
        v = v.toLowerCase(Locale.ROOT);
        if (!v.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("E-mail inválido");
        }
        return v;
    }

    private static String telefone(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String d = valor.replaceAll("\\D", "");
        if (d.startsWith("55") && d.length() > 11) {
            d = d.substring(2);
        }
        if (d.length() < 10 || d.length() > 11) {
            throw new IllegalArgumentException("Telefone inválido: use DDD e número");
        }
        return d;
    }

    public String razaoSocial() { return razaoSocial; }
    public String nomeFantasia() { return nomeFantasia; }
    public String cnpj() { return cnpj; }
    public String endereco() { return endereco; }
    public String email() { return email; }
    public String telefone() { return telefone; }
    public String site() { return site; }
    public long versao() { return versao; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
}

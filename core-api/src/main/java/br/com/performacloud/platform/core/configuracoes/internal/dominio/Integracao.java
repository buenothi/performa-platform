package br.com.performacloud.platform.core.configuracoes.internal.dominio;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuração de uma integração. Parâmetros ficam em claro; segredos, cifrados pelo {@link Cofre}. Ativar exige os
 * campos obrigatórios preenchidos.
 */
public final class Integracao {

    private final TipoIntegracao tipo;
    private boolean ativa;
    private String ambiente;
    private final Map<String, String> parametros;
    /** Nome do campo → texto cifrado. */
    private final Map<String, String> segredos;
    private final long versao;
    private Instant atualizadoEm;
    private String atualizadoPor;

    public Integracao(TipoIntegracao tipo, boolean ativa, String ambiente, Map<String, String> parametros,
                      Map<String, String> segredos, long versao, Instant atualizadoEm, String atualizadoPor) {
        this.tipo = tipo;
        this.ativa = ativa;
        this.ambiente = ambiente;
        this.parametros = new LinkedHashMap<>(parametros);
        this.segredos = new LinkedHashMap<>(segredos);
        this.versao = versao;
        this.atualizadoEm = atualizadoEm;
        this.atualizadoPor = atualizadoPor;
    }

    /** Ainda não configurada: inativa, no primeiro ambiente da lista. */
    public static Integracao nova(TipoIntegracao tipo) {
        return new Integracao(tipo, false, tipo.ambientes().get(0), Map.of(), Map.of(), 0, null, null);
    }

    /**
     * @param segredosNovos {@code null} num campo mantém o atual; texto vazio apaga; outro texto troca
     */
    public record Alteracao(boolean ativa, String ambiente, Map<String, String> parametros, Map<String, String> segredosNovos) {
    }

    public void alterar(Alteracao a, Cofre cofre, String usuario, Instant agora) {
        String amb = a.ambiente() == null ? ambiente : a.ambiente().trim().toUpperCase();
        if (!tipo.ambientes().contains(amb)) {
            throw new IllegalArgumentException("Ambiente inválido para " + tipo.nome() + ": use " + String.join(" ou ", tipo.ambientes()));
        }
        Map<String, String> novosParametros = new LinkedHashMap<>();
        if (a.parametros() != null) {
            a.parametros().forEach((nome, valor) -> {
                TipoIntegracao.Campo c = tipo.campo(nome)
                        .filter(x -> !x.segredo())
                        .orElseThrow(() -> new IllegalArgumentException("Campo desconhecido: " + nome));
                if (valor != null && !valor.isBlank()) {
                    String v = valor.trim();
                    if (v.length() > 500) {
                        throw new IllegalArgumentException(c.rotulo() + " passa de 500 caracteres");
                    }
                    if (nome.startsWith("url") && !v.matches("https?://\\S+")) {
                        throw new IllegalArgumentException(c.rotulo() + " precisa começar com http:// ou https://");
                    }
                    if (nome.endsWith("_wss") && !v.matches("wss://\\S+")) {
                        throw new IllegalArgumentException(c.rotulo() + " precisa começar com wss://");
                    }
                    if (nome.startsWith("prefixo") && !v.matches("[0-9*#]{1,5}")) {
                        throw new IllegalArgumentException(c.rotulo() + ": use até 5 dígitos, * ou #");
                    }
                    if (nome.equals("servidores_ice")) {
                        v = servidoresIce(v, c.rotulo());
                    }
                    novosParametros.put(nome, nome.startsWith("url") ? v.replaceAll("/+$", "") : v);
                }
            });
        }
        Map<String, String> novosSegredos = new LinkedHashMap<>(segredos);
        if (a.segredosNovos() != null) {
            for (Map.Entry<String, String> e : a.segredosNovos().entrySet()) {
                TipoIntegracao.Campo c = tipo.campo(e.getKey())
                        .filter(TipoIntegracao.Campo::segredo)
                        .orElseThrow(() -> new IllegalArgumentException("Campo desconhecido: " + e.getKey()));
                String valor = e.getValue();
                if (valor == null) {
                    continue;
                }
                if (valor.isBlank()) {
                    novosSegredos.remove(c.nome());
                } else {
                    if (!cofre.disponivel()) {
                        throw new CofreIndisponivelException();
                    }
                    if (valor.length() > 4000) {
                        throw new IllegalArgumentException(c.rotulo() + " é longo demais");
                    }
                    if (c.nome().endsWith("url") && !valor.trim().matches("https?://\\S+")) {
                        throw new IllegalArgumentException(c.rotulo() + " precisa começar com http:// ou https://");
                    }
                    novosSegredos.put(c.nome(), cofre.cifrar(valor.trim(), contexto(c.nome())));
                }
            }
        }
        if (a.ativa()) {
            for (TipoIntegracao.Campo c : tipo.campos()) {
                boolean preenchido = c.segredo() ? novosSegredos.containsKey(c.nome()) : novosParametros.containsKey(c.nome());
                if (c.obrigatorio() && !preenchido) {
                    throw new IllegalArgumentException("Para ativar, preencha: " + c.rotulo());
                }
            }
        }
        this.ativa = a.ativa();
        this.ambiente = amb;
        this.parametros.clear();
        this.parametros.putAll(novosParametros);
        this.segredos.clear();
        this.segredos.putAll(novosSegredos);
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    /** Lista de URLs STUN/TURN separadas por vírgula, espaço ou quebra de linha; devolve normalizada com ", ". */
    private static String servidoresIce(String valor, String rotulo) {
        java.util.List<String> itens = java.util.Arrays.stream(valor.split("[,;\\s]+")).filter(x -> !x.isBlank()).toList();
        for (String item : itens) {
            if (!item.matches("(stun|stuns|turn|turns):[^\\s]+")) {
                throw new IllegalArgumentException(rotulo + ": \"" + item + "\" precisa começar com stun:, stuns:, turn: ou turns:");
            }
        }
        return String.join(", ", itens);
    }

    public String contexto(String campo) {
        return tipo.name() + "." + campo;
    }

    public boolean configurada() {
        return atualizadoEm != null;
    }

    public TipoIntegracao tipo() { return tipo; }
    public boolean ativa() { return ativa; }
    public String ambiente() { return ambiente; }
    public Map<String, String> parametros() { return Map.copyOf(parametros); }
    public Map<String, String> segredos() { return Map.copyOf(segredos); }
    public long versao() { return versao; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
}

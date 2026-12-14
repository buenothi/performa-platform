package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Um tipo de alerta ligado ou não, para quais destinos e, quando se aplica, com qual limite de dias. */
public final class RegraDeAlerta {

    public static final int MAX_DESTINOS = 10;

    private final TipoDeAlerta tipo;
    private boolean ativa;
    private Integer dias;
    private final List<Destino> destinos;
    private final long versao;
    private Instant atualizadoEm;
    private String atualizadoPor;

    public RegraDeAlerta(TipoDeAlerta tipo, boolean ativa, Integer dias, List<Destino> destinos, long versao,
                         Instant atualizadoEm, String atualizadoPor) {
        this.tipo = tipo;
        this.ativa = ativa;
        this.dias = tipo.usaDias() ? (dias == null ? tipo.diasPadrao() : dias) : null;
        this.destinos = new ArrayList<>(destinos);
        this.versao = versao;
        this.atualizadoEm = atualizadoEm;
        this.atualizadoPor = atualizadoPor;
    }

    /** Ainda não configurada: desligada, sem destinos, com o prazo padrão. */
    public static RegraDeAlerta nova(TipoDeAlerta tipo) {
        return new RegraDeAlerta(tipo, false, null, List.of(), 0, null, null);
    }

    public void alterar(boolean ativa, Integer dias, List<Destino> destinos, String usuario, Instant agora) {
        List<Destino> unicos = new ArrayList<>(new LinkedHashSet<>(destinos == null ? List.of() : destinos));
        if (unicos.size() > MAX_DESTINOS) {
            throw new IllegalArgumentException("No máximo " + MAX_DESTINOS + " destinos por alerta");
        }
        if (ativa && unicos.isEmpty()) {
            throw new IllegalArgumentException("Para ligar o alerta, escolha pelo menos um destino");
        }
        if (tipo.usaDias()) {
            int d = dias == null ? tipo.diasPadrao() : dias;
            if (d < 1 || d > 90) {
                throw new IllegalArgumentException("O limite de dias vai de 1 a 90");
            }
            this.dias = d;
        }
        this.ativa = ativa;
        this.destinos.clear();
        this.destinos.addAll(unicos);
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    public TipoDeAlerta tipo() { return tipo; }
    public boolean ativa() { return ativa; }
    public Integer dias() { return dias; }
    public List<Destino> destinos() { return List.copyOf(destinos); }
    public long versao() { return versao; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
}

package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * O plano inteiro em memória, para os relatórios: hierarquia, ordem pelo código e as classificações herdadas
 * (DRE e fluxo de caixa valem para a conta e as filhas que não dizem outra coisa).
 */
public final class PlanoDeContas {

    /** Ordena 1.10 depois de 1.9 (por partes numéricas, e não como texto). */
    public static final Comparator<String> ORDEM_DO_CODIGO = (a, b) -> {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            int c = Long.compare(Long.parseLong(x[i]), Long.parseLong(y[i]));
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(x.length, y.length);
    };

    private final List<Conta> contas;
    private final Map<UUID, Conta> porId = new HashMap<>();
    private final Map<UUID, List<Conta>> filhas = new HashMap<>();

    public PlanoDeContas(List<Conta> contas) {
        this.contas = contas.stream().sorted(Comparator.comparing(Conta::codigo, ORDEM_DO_CODIGO)).toList();
        for (Conta c : this.contas) {
            porId.put(c.id(), c);
            if (c.contaPaiId() != null) {
                filhas.computeIfAbsent(c.contaPaiId(), k -> new ArrayList<>()).add(c);
            }
        }
    }

    /** Todas, na ordem do código. */
    public List<Conta> contas() {
        return contas;
    }

    public Optional<Conta> conta(UUID id) {
        return Optional.ofNullable(porId.get(id));
    }

    public Conta exigir(UUID id) {
        Conta c = porId.get(id);
        if (c == null) {
            throw new NaoEncontradoException("Conta " + id + " não existe no plano");
        }
        return c;
    }

    public List<Conta> filhas(UUID id) {
        return filhas.getOrDefault(id, List.of());
    }

    /** A conta e as mães até o primeiro nível, da própria conta para cima. */
    public List<Conta> linhagem(UUID id) {
        List<Conta> l = new ArrayList<>();
        Conta c = porId.get(id);
        while (c != null) {
            l.add(c);
            c = c.contaPaiId() == null ? null : porId.get(c.contaPaiId());
        }
        return l;
    }

    /** Linha da DRE: a da conta ou da mãe mais próxima que tenha; sem nenhuma, outras receitas ou despesas operacionais. */
    public ClasseDre classeDre(UUID contaId) {
        for (Conta c : linhagem(contaId)) {
            if (c.classeDre() != null) {
                return c.classeDre();
            }
        }
        return exigir(contaId).grupo() == GrupoContabil.RECEITA ? ClasseDre.OUTRAS_RECEITAS
                : ClasseDre.DESPESA_OPERACIONAL;
    }

    /** Atividade do fluxo de caixa: a da conta ou da mãe mais próxima que tenha; sem nenhuma, operacional. */
    public AtividadeDoFluxo atividade(UUID contaId) {
        for (Conta c : linhagem(contaId)) {
            if (c.atividadeFluxo() != null) {
                return c.atividadeFluxo();
            }
        }
        return AtividadeDoFluxo.OPERACIONAL;
    }

    public boolean disponibilidade(UUID contaId) {
        Conta c = porId.get(contaId);
        return c != null && c.disponibilidade();
    }
}

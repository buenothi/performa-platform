package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Conta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ContaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.LancamentoRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NaoEncontradoException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.OrigemDoLancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Partida;

/** O livro: lançamentos manuais e automáticos, sempre por aqui, e estornos. */
@Service
@Transactional
public class EscrituracaoService {

    private static final int LIMITE = 1000;

    private final LancamentoRepositorio lancamentos;
    private final ContaRepositorio contas;
    private final Clock clock;

    EscrituracaoService(LancamentoRepositorio lancamentos, ContaRepositorio contas, Clock clock) {
        this.lancamentos = lancamentos;
        this.contas = contas;
        this.clock = clock;
    }

    /** Lançamento feito à mão pelo time (ex.: integralização de capital, compra de um bem, empréstimo). */
    public Lancamento lancarManual(LocalDate data, String historico, String documento, List<Partida> partidas,
                                   String autor) {
        return lancar(data, historico, documento, OrigemDoLancamento.MANUAL, null, partidas, autor);
    }

    /** Valida as contas (analíticas e ativas) e grava. Usado também pela cobrança e pelas despesas. */
    public Lancamento lancar(LocalDate data, String historico, String documento, OrigemDoLancamento origem,
                             UUID origemId, List<Partida> partidas, String autor) {
        if (partidas != null) {
            for (Partida p : partidas) {
                Conta c = contas.buscar(p.contaId())
                        .orElseThrow(() -> new NaoEncontradoException("Conta " + p.contaId() + " não encontrada"));
                c.exigirLancavel();
            }
        }
        Instant agora = clock.instant();
        return lancamentos.salvar(Lancamento.novo(Ids.novo(agora), data, historico, documento, origem, origemId, null,
                partidas, autor, agora));
    }

    /**
     * Estorno pedido pelo time. Só lançamentos manuais: os automáticos (faturamento, recebimento, despesa,
     * pagamento) se desfazem pela cobrança ou pela despesa, para o título não ficar diferente do livro.
     */
    public Lancamento estornarManual(UUID id, LocalDate data, String motivo, String autor) {
        if (buscar(id).origem() != OrigemDoLancamento.MANUAL) {
            throw new br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException("Este lançamento foi feito pela automação; cancele a cobrança ou a"
                    + " despesa de origem para desfazê-lo");
        }
        return estornar(id, data, motivo, autor);
    }

    /** Estorna (lançamento inverso). A data padrão é hoje. */
    public Lancamento estornar(UUID id, LocalDate data, String motivo, String autor) {
        Lancamento original = buscar(id);
        Instant agora = clock.instant();
        LocalDate quando = data == null ? CalendarioDeFaturamento.hoje(clock) : data;
        if (quando.isBefore(original.data())) {
            quando = original.data();
        }
        Lancamento estorno = lancamentos.salvar(original.estorno(Ids.novo(agora), quando, motivo, autor, agora));
        lancamentos.marcarEstornado(original.id(), estorno.id());
        return estorno;
    }

    @Transactional(readOnly = true)
    public Lancamento buscar(UUID id) {
        return lancamentos.buscar(id)
                .orElseThrow(() -> new NaoEncontradoException("Lançamento " + id + " não encontrado"));
    }

    @Transactional(readOnly = true)
    public List<Lancamento> listar(LocalDate de, LocalDate ate, UUID contaId, OrigemDoLancamento origem,
                                   String busca) {
        String termo = busca == null || busca.isBlank() ? null : busca.strip().toLowerCase(java.util.Locale.ROOT);
        return lancamentos.listar(new LancamentoRepositorio.Filtro(de, ate, contaId, origem, termo, LIMITE));
    }
}

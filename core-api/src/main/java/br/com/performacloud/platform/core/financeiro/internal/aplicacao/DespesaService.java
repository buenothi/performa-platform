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
import br.com.performacloud.platform.core.financeiro.internal.dominio.Despesa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.DespesaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.GrupoContabil;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NaoEncontradoException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.OrigemDoLancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PapelDaConta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Partida;
import br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaDespesa;

/** Despesas: contas a pagar, do registro (competência) ao pagamento (caixa). */
@Service
@Transactional
public class DespesaService {

    private final DespesaRepositorio despesas;
    private final EscrituracaoService escrituracao;
    private final PlanoDeContasService plano;
    private final Clock clock;

    DespesaService(DespesaRepositorio despesas, EscrituracaoService escrituracao, PlanoDeContasService plano,
                   Clock clock) {
        this.despesas = despesas;
        this.escrituracao = escrituracao;
        this.plano = plano;
        this.clock = clock;
    }

    /**
     * Registra a conta a pagar: a despesa (ou o bem, se a conta for do Ativo, como um computador) a débito e
     * Fornecedores a crédito. Com {@code pagaEm}, já registra o pagamento.
     */
    public Despesa registrar(Despesa.Dados dados, LocalDate pagaEm, UUID contaPagamentoId, String autor) {
        Conta conta = plano.buscar(dados.contaId());
        if (conta.grupo() != GrupoContabil.DESPESA && conta.grupo() != GrupoContabil.ATIVO) {
            throw new RegraContabilException("Uma despesa vai numa conta de custo/despesa ou do Ativo (compra de bem)");
        }
        if (conta.disponibilidade()) {
            throw new RegraContabilException("Para mover dinheiro entre caixa e bancos, faça um lançamento manual");
        }
        Instant agora = clock.instant();
        Despesa d = Despesa.nova(Ids.novo(agora), dados, autor, agora);
        Lancamento l = escrituracao.lancar(escrituracao.dataAberta(d.competencia()), historico(d), d.documento(),
                OrigemDoLancamento.DESPESA,
                d.id(), List.of(Partida.debito(conta.id(), d.valor()),
                        Partida.credito(plano.doPapel(PapelDaConta.FORNECEDORES).id(), d.valor())), autor);
        d.registrarLancamento(l.id());
        Despesa salva = despesas.salvar(d, true);
        return pagaEm == null ? salva : pagar(salva.id(), pagaEm, contaPagamentoId, autor);
    }

    public Despesa pagar(UUID id, LocalDate data, UUID contaPagamentoId, String autor) {
        Despesa d = buscar(id);
        Conta banco = contaPagamentoId == null ? plano.doPapel(PapelDaConta.BANCO_PADRAO) : plano.buscar(contaPagamentoId);
        if (!banco.disponibilidade()) {
            throw new RegraContabilException("O pagamento precisa sair de uma conta de caixa ou banco");
        }
        LocalDate quando = data == null ? CalendarioDeFaturamento.hoje(clock) : data;
        Lancamento l = escrituracao.lancar(quando, "Pagamento: " + historico(d), d.documento(),
                OrigemDoLancamento.PAGAMENTO, d.id(),
                List.of(Partida.debito(plano.doPapel(PapelDaConta.FORNECEDORES).id(), d.valor()),
                        Partida.credito(banco.id(), d.valor())), autor);
        d.pagar(quando, banco.id(), l.id(), autor, clock.instant());
        return despesas.salvar(d, false);
    }

    /** Desfaz um pagamento lançado por engano: estorna o pagamento e a despesa volta a pendente. */
    public Despesa desfazerPagamento(UUID id, String motivo, String autor) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Conte por que o pagamento está sendo desfeito");
        }
        Despesa d = buscar(id);
        UUID pagamento = d.desfazerPagamento(autor, clock.instant());
        if (pagamento != null) {
            escrituracao.estornar(pagamento, null, "pagamento desfeito: " + motivo.strip(), autor);
        }
        return despesas.salvar(d, false);
    }

    /** Cancela uma pendente e estorna o registro. */
    public Despesa cancelar(UUID id, String autor) {
        Despesa d = buscar(id);
        d.cancelar(autor, clock.instant());
        if (d.lancamentoRegistroId() != null) {
            escrituracao.estornar(d.lancamentoRegistroId(), CalendarioDeFaturamento.hoje(clock), "despesa cancelada", autor);
        }
        return despesas.salvar(d, false);
    }

    @Transactional(readOnly = true)
    public Despesa buscar(UUID id) {
        return despesas.buscar(id).orElseThrow(() -> new NaoEncontradoException("Despesa " + id + " não encontrada"));
    }

    @Transactional(readOnly = true)
    public List<Despesa> listar(StatusDaDespesa status, LocalDate de, LocalDate ate) {
        return despesas.listar(new DespesaRepositorio.Filtro(status, de, ate, 2000));
    }

    private static String historico(Despesa d) {
        return d.fornecedor() == null ? d.descricao() : d.descricao() + " - " + d.fornecedor();
    }
}

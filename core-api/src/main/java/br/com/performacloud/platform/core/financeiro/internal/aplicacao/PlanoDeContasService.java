package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.financeiro.internal.dominio.Conta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ContaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.LancamentoRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NaoEncontradoException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PapelDaConta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PlanoDeContas;
import br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.TipoDeConta;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Plano de contas: o time cria, renomeia, classifica e desativa contas livremente, sob os quatro grupos fixos. */
@Service
@Transactional
public class PlanoDeContasService {

    private final ContaRepositorio contas;
    private final LancamentoRepositorio lancamentos;
    private final Clock clock;

    PlanoDeContasService(ContaRepositorio contas, LancamentoRepositorio lancamentos, Clock clock) {
        this.contas = contas;
        this.lancamentos = lancamentos;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PlanoDeContas plano() {
        return new PlanoDeContas(contas.listar());
    }

    @Transactional(readOnly = true)
    public Conta buscar(UUID id) {
        return contas.buscar(id).orElseThrow(() -> new NaoEncontradoException("Conta " + id + " não encontrada"));
    }

    /** A conta que faz o papel na automação. */
    @Transactional(readOnly = true)
    public Conta doPapel(PapelDaConta papel) {
        return contas.porPapel(papel).orElseThrow(() -> new RegraContabilException(
                "Nenhuma conta está marcada como " + papel + " no plano de contas"));
    }

    public Conta criar(UUID paiId, String codigo, TipoDeConta tipo, Conta.Dados dados, String autor) {
        Conta pai = buscar(paiId);
        String cod = codigo == null ? null : codigo.strip();
        if (cod != null && contas.existeCodigo(cod)) {
            throw new RegraContabilException("Já existe uma conta com o código " + cod);
        }
        if (pai.tipo() == TipoDeConta.SINTETICA && pai.ativa() == false) {
            throw new RegraContabilException("A conta " + pai.rotulo() + " está desativada");
        }
        Instant agora = clock.instant();
        return contas.salvar(Conta.nova(Ids.novo(agora), pai, cod, tipo, dados, autor, agora), true);
    }

    public Conta atualizar(UUID id, long versao, Conta.Dados dados, boolean ativa, String autor) {
        Conta conta = buscar(id);
        if (conta.versao() != versao) {
            throw new VersaoDesatualizadaException("Conta", id);
        }
        Conta pai = conta.contaPaiId() == null ? null : buscar(conta.contaPaiId());
        Instant agora = clock.instant();
        conta.atualizar(dados, pai, autor, agora);
        if (conta.ativa() != ativa) {
            conta.ativar(ativa, autor, agora);
        }
        return contas.salvar(conta, false);
    }

    /** Só conta sem lançamentos, sem subcontas e sem papel na automação; as outras se desativam. */
    public void excluir(UUID id) {
        Conta conta = buscar(id);
        if (conta.contaPaiId() == null) {
            throw new RegraContabilException("Os grupos de primeiro nível não podem ser excluídos");
        }
        if (conta.papel() != null) {
            throw new RegraContabilException("A conta " + conta.rotulo() + " é usada pela automação (" + conta.papel()
                    + "); passe esse papel para outra conta antes");
        }
        if (!plano().filhas(id).isEmpty()) {
            throw new RegraContabilException("A conta " + conta.rotulo() + " tem subcontas");
        }
        if (lancamentos.contaTemPartidas(id)) {
            throw new RegraContabilException("A conta " + conta.rotulo()
                    + " já tem lançamentos e não pode ser excluída; desative-a");
        }
        contas.excluir(id);
    }

    /** Passa o papel da automação para outra conta analítica (ex.: um banco novo para os recebimentos). */
    public Conta definirPapel(PapelDaConta papel, UUID contaId, String autor) {
        Conta nova = buscar(contaId);
        Instant agora = clock.instant();
        contas.porPapel(papel).filter(atual -> !atual.id().equals(contaId)).ifPresent(atual -> {
            atual.assumirPapel(null, autor, agora);
            contas.salvar(atual, false);
        });
        if (nova.papel() != null && nova.papel() != papel) {
            throw new RegraContabilException("A conta " + nova.rotulo() + " já faz o papel " + nova.papel());
        }
        nova.assumirPapel(papel, autor, agora);
        return contas.salvar(nova, false);
    }

    @Transactional(readOnly = true)
    public List<Conta> listar() {
        return plano().contas();
    }
}

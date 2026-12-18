package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.financeiro.internal.dominio.ApuracaoDoResultado;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Exercicio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ExercicioRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.LancamentoRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.OrigemDoLancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PapelDaConta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException;

/**
 * Encerramento do exercício e fechamento do período. Encerrar apura o resultado em 31/12 (receitas e despesas zeradas
 * contra Lucros ou prejuízos acumulados) e fecha o ano para lançamentos; reabrir estorna a apuração. O fechamento do
 * mês (bloquear até uma data) impede lançamentos com data até ela, sem apurar nada.
 */
@Service
@Transactional
public class ExercicioService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ExercicioRepositorio exercicios;
    private final LancamentoRepositorio lancamentos;
    private final EscrituracaoService escrituracao;
    private final PlanoDeContasService plano;
    private final Clock clock;

    ExercicioService(ExercicioRepositorio exercicios, LancamentoRepositorio lancamentos,
                     EscrituracaoService escrituracao, PlanoDeContasService plano, Clock clock) {
        this.exercicios = exercicios;
        this.lancamentos = lancamentos;
        this.escrituracao = escrituracao;
        this.plano = plano;
        this.clock = clock;
    }

    public enum Situacao { ABERTO, ENCERRADO, REABERTO }

    /**
     * Um ano do livro.
     *
     * @param resultado o apurado (encerrado) ou o de agora (aberto), sem o encerramento
     * @param registro  o encerramento gravado (nulo se o ano nunca foi encerrado)
     */
    public record SituacaoDoExercicio(int ano, Situacao situacao, BigDecimal resultado, Exercicio registro,
                                      boolean podeEncerrar, boolean podeReabrir, String motivoSemEncerrar) {
    }

    public record Fechamento(Optional<LocalDate> bloqueadoAte, List<SituacaoDoExercicio> exercicios) {
    }

    /** Os anos do livro (do primeiro lançamento até o ano atual), do mais recente para o mais antigo. */
    @Transactional(readOnly = true)
    public Fechamento situacao() {
        int atual = CalendarioDeFaturamento.hoje(clock).getYear();
        int primeiro = exercicios.primeiroAnoComLancamento().orElse(atual);
        Map<Integer, Exercicio> gravados = exercicios.listar().stream()
                .collect(Collectors.toMap(Exercicio::ano, e -> e));
        int ultimoEncerrado = gravados.values().stream().filter(Exercicio::encerrado).mapToInt(Exercicio::ano).max()
                .orElse(0);
        List<SituacaoDoExercicio> anos = new ArrayList<>();
        boolean anterioresEncerrados = true;
        for (int ano = Math.min(primeiro, atual); ano <= atual; ano++) {
            Exercicio e = gravados.get(ano);
            boolean encerrado = e != null && e.encerrado();
            BigDecimal resultado = encerrado ? e.resultado() : apurar(ano).resultado();
            String motivo = null;
            if (!encerrado) {
                if (ano >= atual) {
                    motivo = "O exercício só pode ser encerrado depois de 31/12/" + ano;
                } else if (!anterioresEncerrados) {
                    motivo = "Encerre antes os exercícios anteriores";
                }
            }
            anos.add(new SituacaoDoExercicio(ano, encerrado ? Situacao.ENCERRADO
                    : e != null ? Situacao.REABERTO : Situacao.ABERTO, resultado, e,
                    !encerrado && motivo == null, encerrado && ano == ultimoEncerrado, motivo));
            anterioresEncerrados = anterioresEncerrados && encerrado;
        }
        return new Fechamento(exercicios.bloqueadoAte(), anos.reversed());
    }

    /** Apura o resultado do ano em 31/12 e fecha o período até essa data. */
    public SituacaoDoExercicio encerrar(int ano, String autor) {
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        if (ano >= hoje.getYear()) {
            throw new RegraContabilException("O exercício de " + ano + " só pode ser encerrado depois de 31/12/" + ano);
        }
        Optional<Exercicio> atual = exercicios.buscar(ano);
        if (atual.filter(Exercicio::encerrado).isPresent()) {
            throw new RegraContabilException("O exercício de " + ano + " já está encerrado");
        }
        int primeiro = exercicios.primeiroAnoComLancamento().orElse(ano);
        for (int anterior = primeiro; anterior < ano; anterior++) {
            if (exercicios.buscar(anterior).filter(Exercicio::encerrado).isEmpty()) {
                throw new RegraContabilException("Encerre antes o exercício de " + anterior);
            }
        }
        LocalDate fim = LocalDate.of(ano, 12, 31);
        Optional<LocalDate> limite = exercicios.bloqueadoAte();
        if (limite.isPresent() && !limite.get().isBefore(fim)) {
            throw new RegraContabilException("O período está fechado até " + limite.get().format(DATA)
                    + ": volte o fechamento para antes de 31/12/" + ano + " para encerrar o exercício");
        }
        ApuracaoDoResultado apuracao = apurar(ano);
        Lancamento l = apuracao.partidas().isEmpty() ? null
                : escrituracao.lancar(fim, "Encerramento do exercício de " + ano + ": apuração do resultado", null,
                        OrigemDoLancamento.ENCERRAMENTO, null, apuracao.partidas(), autor);
        Instant agora = clock.instant();
        Exercicio e = new Exercicio(ano, Exercicio.Status.ENCERRADO, apuracao.resultado(), l == null ? null : l.id(),
                agora, autor, null, null, null);
        exercicios.salvar(e);
        if (limite.isEmpty() || limite.get().isBefore(fim)) {
            exercicios.bloquearAte(fim);
        }
        return linha(e);
    }

    /** Estorna a apuração do último exercício encerrado e reabre o período a partir de 01/01 daquele ano. */
    public SituacaoDoExercicio reabrir(int ano, String motivo, String autor) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Conte por que o exercício está sendo reaberto");
        }
        Exercicio e = exercicios.buscar(ano).filter(Exercicio::encerrado)
                .orElseThrow(() -> new RegraContabilException("O exercício de " + ano + " não está encerrado"));
        boolean temPosterior = exercicios.listar().stream().anyMatch(x -> x.encerrado() && x.ano() > ano);
        if (temPosterior) {
            throw new RegraContabilException("Reabra antes os exercícios posteriores a " + ano);
        }
        LocalDate inicio = LocalDate.of(ano, 1, 1);
        if (exercicios.bloqueadoAte().filter(l -> !l.isBefore(inicio)).isPresent()) {
            exercicios.bloquearAte(inicio.minusDays(1));
        }
        if (e.lancamentoId() != null) {
            escrituracao.estornar(e.lancamentoId(), e.fim(), "reabertura do exercício de " + ano + ": "
                    + motivo.strip(), autor);
        }
        Exercicio reaberto = new Exercicio(ano, Exercicio.Status.REABERTO, e.resultado(), e.lancamentoId(),
                e.encerradoEm(), e.encerradoPor(), clock.instant(), autor, motivo.strip());
        exercicios.salvar(reaberto);
        return linha(reaberto);
    }

    /**
     * Fecha (ou reabre) o período até a data: nenhum lançamento com data até ela. Não volta para antes do fim do
     * último exercício encerrado; nulo abre tudo o que não está encerrado.
     */
    public Optional<LocalDate> bloquearAte(LocalDate data) {
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        if (data != null && data.isAfter(hoje)) {
            throw new IllegalArgumentException("Não dá para fechar um período que ainda não terminou");
        }
        Optional<LocalDate> minimo = exercicios.listar().stream().filter(Exercicio::encerrado)
                .map(Exercicio::fim).max(LocalDate::compareTo);
        if (minimo.isPresent() && (data == null || data.isBefore(minimo.get()))) {
            throw new RegraContabilException("O exercício de " + minimo.get().getYear()
                    + " está encerrado: para lançar antes de " + minimo.get().plusDays(1).format(DATA)
                    + ", reabra o exercício");
        }
        exercicios.bloquearAte(data);
        return Optional.ofNullable(data);
    }

    private ApuracaoDoResultado apurar(int ano) {
        return ApuracaoDoResultado.apurar(plano.plano(), lancamentos.movimentosSemEncerramento(
                LocalDate.of(ano, 1, 1), LocalDate.of(ano, 12, 31)), plano.doPapel(PapelDaConta.LUCROS_ACUMULADOS).id());
    }

    private SituacaoDoExercicio linha(Exercicio e) {
        return new SituacaoDoExercicio(e.ano(), e.encerrado() ? Situacao.ENCERRADO : Situacao.REABERTO,
                e.encerrado() ? e.resultado() : apurar(e.ano()).resultado(), e, false, e.encerrado(), null);
    }
}

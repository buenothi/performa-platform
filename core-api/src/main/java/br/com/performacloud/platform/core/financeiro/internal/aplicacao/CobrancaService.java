package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.clientes.FichaDaEmpresa;
import br.com.performacloud.platform.core.contatos.Contatos;
import br.com.performacloud.platform.core.contatos.ResumoDoContato;
import br.com.performacloud.platform.core.contratos.Contratos;
import br.com.performacloud.platform.core.contratos.Contratos.ContratoEmVigor;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.Pagador;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.Situacao;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CobrancaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Conta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Dinheiro;
import br.com.performacloud.platform.core.financeiro.internal.dominio.FormaDePagamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.GrupoContabil;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NaoEncontradoException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.OrigemDoLancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PapelDaConta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Partida;
import br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.TipoDeCobranca;

/**
 * Receitas: o faturamento automático dos contratos ativos, as cobranças avulsas, as baixas (à mão ou pelo banco) e o
 * controle diário de adimplência. Cada fato vira lançamento no livro pela {@link EscrituracaoService}.
 */
@Service
@Transactional
public class CobrancaService {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    /** Uma cobrança nunca nasce vencida: se o vencimento normal já passou, o cliente ganha este prazo. */
    private static final int PRAZO_MINIMO_DIAS = 3;

    private final CobrancaRepositorio cobrancas;
    private final ConfiguracaoRepositorio configuracao;
    private final EscrituracaoService escrituracao;
    private final PlanoDeContasService plano;
    private final Contratos contratos;
    private final Empresas empresas;
    private final Contatos contatos;
    private final Clock clock;

    CobrancaService(CobrancaRepositorio cobrancas, ConfiguracaoRepositorio configuracao,
                    EscrituracaoService escrituracao, PlanoDeContasService plano, Contratos contratos,
                    Empresas empresas, Contatos contatos, Clock clock) {
        this.cobrancas = cobrancas;
        this.configuracao = configuracao;
        this.escrituracao = escrituracao;
        this.plano = plano;
        this.contratos = contratos;
        this.empresas = empresas;
        this.contatos = contatos;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- consulta

    @Transactional(readOnly = true)
    public Cobranca buscar(UUID id) {
        return cobrancas.buscar(id).orElseThrow(() -> new NaoEncontradoException("Cobrança " + id + " não encontrada"));
    }

    @Transactional(readOnly = true)
    public List<Cobranca> listar(StatusDaCobranca status, UUID empresaId, LocalDate de, LocalDate ate) {
        return cobrancas.listar(new CobrancaRepositorio.Filtro(status, empresaId, de, ate, 2000));
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> nomes(List<Cobranca> lista) {
        return empresas.razoesSociais(lista.stream().map(Cobranca::empresaId).distinct().toList());
    }

    // ---------------------------------------------------------------- faturamento automático

    /**
     * Gera as cobranças devidas até {@code hoje} de todos os contratos em vigor: a implantação uma vez e uma
     * mensalidade por competência. Pode rodar quantas vezes quiser no dia: o que já existe não se repete.
     *
     * @param comGateway banco de cobrança que vai receber as novas (vazio = controle manual)
     * @return quantas cobranças nasceram
     */
    public int faturarContratos(LocalDate hoje, Optional<Gateway> comGateway) {
        ConfiguracaoFinanceira config = configuracao.carregar();
        Gateway gateway = comGateway.filter(g -> config.envioAutomatico()).orElse(Gateway.MANUAL);
        int geradas = 0;
        for (ContratoEmVigor c : contratos.emVigor()) {
            List<YearMonth> devidas = CalendarioDeFaturamento.competenciasDevidas(c.vigenciaInicio(),
                    c.vigenciaFim(), c.renovacaoAutomatica(), config, hoje);
            if (devidas.isEmpty()) {
                continue;
            }
            if (c.valorImplantacao().signum() > 0 && !cobrancas.implantacaoGerada(c.contratoId())) {
                YearMonth primeira = devidas.getFirst();
                gerar(c, TipoDeCobranca.IMPLANTACAO, primeira, c.valorImplantacao(),
                        "Implantação - contrato " + c.numero(), config, gateway, hoje);
                geradas++;
            }
            if (c.valorMensal().signum() <= 0) {
                continue;
            }
            for (YearMonth m : devidas) {
                if (cobrancas.existe(c.contratoId(), TipoDeCobranca.MENSALIDADE, m.atDay(1))) {
                    continue;
                }
                gerar(c, TipoDeCobranca.MENSALIDADE, m, c.valorMensal(), "Mensalidade " + mesPorExtenso(m)
                        + " - contrato " + c.numero(), config, gateway, hoje);
                geradas++;
            }
        }
        return geradas;
    }

    private void gerar(ContratoEmVigor c, TipoDeCobranca tipo, YearMonth competencia, BigDecimal valor,
                       String descricao, ConfiguracaoFinanceira config, Gateway gateway, LocalDate hoje) {
        LocalDate vencimento = config.vencimento(competencia);
        LocalDate minimo = hoje.plusDays(PRAZO_MINIMO_DIAS);
        if (vencimento.isBefore(minimo)) {
            vencimento = minimo;
        }
        Instant agora = clock.instant();
        Cobranca cobranca = Cobranca.nova(Ids.novo(agora), c.empresaId(), c.contratoId(), c.numero(), tipo,
                competencia.atDay(1), descricao, valor, vencimento, config.forma(), gateway, "sistema", agora);
        emitir(cobranca, tipo == TipoDeCobranca.IMPLANTACAO ? PapelDaConta.RECEITA_IMPLANTACAO
                : PapelDaConta.RECEITA_MENSALIDADE, "sistema");
    }

    /** Cobrança lançada à mão (serviço fora de contrato, reembolso...). */
    public Cobranca criarAvulsa(UUID empresaId, String descricao, BigDecimal valor, LocalDate vencimento,
                                LocalDate competencia, FormaDePagamento forma, UUID contaReceitaId,
                                boolean enviarAoBanco, String autor) {
        if (!empresas.existe(empresaId)) {
            throw new NaoEncontradoException("Empresa " + empresaId + " não encontrada");
        }
        Instant agora = clock.instant();
        Cobranca cobranca = Cobranca.nova(Ids.novo(agora), empresaId, null, null, TipoDeCobranca.AVULSA, competencia,
                descricao, valor, vencimento, forma == null ? configuracao.carregar().forma() : forma,
                enviarAoBanco ? Gateway.ASAAS : Gateway.MANUAL, autor, agora);
        Conta receita = contaReceitaId == null ? plano.doPapel(PapelDaConta.RECEITA_AVULSA) : plano.buscar(contaReceitaId);
        if (receita.grupo() != GrupoContabil.RECEITA) {
            throw new RegraContabilException("A conta da cobrança precisa ser de receita");
        }
        return emitir(cobranca, receita, autor);
    }

    private Cobranca emitir(Cobranca cobranca, PapelDaConta receita, String autor) {
        return emitir(cobranca, plano.doPapel(receita), autor);
    }

    /** Reconhece a receita na competência: Clientes a receber (D) contra a receita (C). */
    private Cobranca emitir(Cobranca cobranca, Conta receita, String autor) {
        Conta clientes = plano.doPapel(PapelDaConta.CLIENTES);
        Lancamento l = escrituracao.lancar(escrituracao.dataAberta(cobranca.competencia()), cobranca.descricao(),
                cobranca.contratoNumero(), OrigemDoLancamento.FATURAMENTO, cobranca.id(),
                List.of(Partida.debito(clientes.id(), cobranca.valor()),
                        Partida.credito(receita.id(), cobranca.valor())), autor);
        cobranca.registrarEmissao(l.id());
        return cobrancas.salvar(cobranca, true);
    }

    // ---------------------------------------------------------------- envio ao banco

    @Transactional(readOnly = true)
    public List<UUID> aguardandoEnvio() {
        return cobrancas.emAberto().stream().filter(Cobranca::aguardandoEnvio).map(Cobranca::id).toList();
    }

    /** Quem paga, para cadastrar no banco: razão social, documento e o e-mail do contato financeiro (ou focal). */
    @Transactional(readOnly = true)
    public Pagador pagador(UUID empresaId) {
        FichaDaEmpresa ficha = empresas.ficha(empresaId)
                .orElseThrow(() -> new NaoEncontradoException("Empresa " + empresaId + " não encontrada"));
        List<ResumoDoContato> lista = contatos.daEmpresa(empresaId);
        String email = lista.stream().filter(c -> c.papeis().contains("FINANCEIRO") && c.email() != null)
                .map(ResumoDoContato::email).findFirst()
                .or(() -> lista.stream().filter(c -> c.papeis().contains("FOCAL") && c.email() != null)
                        .map(ResumoDoContato::email).findFirst())
                .orElse(null);
        return new Pagador(empresaId, ficha.razaoSocial(), ficha.documento(), email,
                ficha.sede() == null ? null : ficha.sede().cep(), ficha.sede() == null ? null : ficha.sede().numero());
    }

    @Transactional(readOnly = true)
    public Optional<String> clienteNoGateway(UUID empresaId, Gateway gateway) {
        return cobrancas.clienteNoGateway(empresaId, gateway);
    }

    public void guardarClienteNoGateway(UUID empresaId, Gateway gateway, String idExterno) {
        cobrancas.guardarClienteNoGateway(empresaId, gateway, idExterno);
    }

    public Cobranca marcarEnviada(UUID id, String idExterno, String link) {
        Cobranca c = buscar(id);
        c.marcarEnviada(idExterno, link, clock.instant());
        return cobrancas.salvar(c, false);
    }

    public void registrarErroDeEnvio(UUID id, String erro) {
        Cobranca c = buscar(id);
        c.registrarErroDeEnvio(erro, clock.instant());
        cobrancas.salvar(c, false);
    }

    /** Uma cobrança controlada à mão passa a ir pelo banco de cobrança (o envio vem em seguida). */
    public Cobranca passarParaOBanco(UUID id, Gateway gateway) {
        Cobranca c = buscar(id);
        if (!c.status().emAberto()) {
            throw new IllegalStateException("Só cobranças em aberto podem ir ao banco");
        }
        if (c.idExterno() != null) {
            throw new IllegalStateException("Esta cobrança já está no banco");
        }
        if (c.valorBaixado().signum() > 0) {
            throw new RegraContabilException("Esta cobrança já tem baixa parcial: o banco cobraria o valor cheio");
        }
        Cobranca nova = new Cobranca(c.id(), c.empresaId(), c.contratoId(), c.contratoNumero(), c.tipo(),
                c.competencia(), c.descricao(), c.valor(), c.vencimento(), c.status(), c.forma(), gateway, null, null,
                null, null, null, null, null, null, c.lancamentoEmissaoId(), null, c.valorBaixado(), c.criadoEm(),
                c.criadoPor(), clock.instant(), "sistema", c.versao());
        return cobrancas.salvar(nova, false);
    }

    // ---------------------------------------------------------------- baixas e controle diário

    /**
     * Baixa à mão (Pix na conta, transferência, dinheiro). Banco (D) pelo recebido, Clientes (C) pelo valor do
     * título, e a diferença em juros recebidos ou descontos concedidos.
     *
     * @param contaId disponibilidade que recebeu (nulo = banco padrão)
     */
    public Cobranca receber(UUID id, LocalDate data, BigDecimal valorRecebido, BigDecimal tarifa, UUID contaId,
                            String autor) {
        Cobranca c = buscar(id);
        return baixar(c, data == null ? CalendarioDeFaturamento.hoje(clock) : data,
                valorRecebido == null ? c.saldo() : valorRecebido, tarifa, destino(c, contaId), autor);
    }

    /**
     * Baixa parcial: entrou só uma parte (acordo, pagamento a menor que vai ser completado). Banco (D) e Clientes (C)
     * pelo que entrou; a cobrança fica em aberto pelo saldo.
     */
    public Cobranca receberParcial(UUID id, LocalDate data, BigDecimal valor, BigDecimal tarifa, UUID contaId,
                                   String autor) {
        Cobranca c = buscar(id);
        Conta banco = destino(c, contaId);
        BigDecimal v = Dinheiro.positivo(valor, "Valor recebido");
        BigDecimal t = tarifa == null ? Dinheiro.ZERO : Dinheiro.naoNegativo(tarifa, "Tarifa");
        if (t.compareTo(v) >= 0) {
            throw new IllegalArgumentException("A tarifa precisa ser menor que o valor recebido");
        }
        c.receberParcial(v, autor, clock.instant());
        List<Partida> partidas = new ArrayList<>();
        partidas.add(Partida.debito(banco.id(), v.subtract(t)));
        if (t.signum() > 0) {
            partidas.add(Partida.debito(plano.doPapel(PapelDaConta.TARIFAS).id(), t));
        }
        partidas.add(Partida.credito(plano.doPapel(PapelDaConta.CLIENTES).id(), v));
        escrituracao.lancar(data == null ? CalendarioDeFaturamento.hoje(clock) : data,
                "Recebimento parcial: " + c.descricao(), c.contratoNumero(), OrigemDoLancamento.RECEBIMENTO, c.id(),
                partidas, autor);
        return cobrancas.salvar(c, false);
    }

    /** Desfaz um recebimento lançado à mão por engano: estorna a baixa e a cobrança volta a ficar em aberto. */
    public Cobranca desfazerRecebimento(UUID id, String motivo, String autor) {
        Cobranca c = buscar(id);
        String m = motivo == null || motivo.isBlank() ? null : motivo.strip();
        if (m == null) {
            throw new IllegalArgumentException("Conte por que o recebimento está sendo desfeito");
        }
        UUID baixa = c.desfazerRecebimento(CalendarioDeFaturamento.hoje(clock), autor, clock.instant());
        if (baixa != null) {
            escrituracao.estornar(baixa, null, "recebimento desfeito: " + m, autor);
        }
        return cobrancas.salvar(c, false);
    }

    /**
     * Perda com cliente inadimplente: o saldo vai de Clientes a receber (C) para Perdas com clientes (D). A receita
     * reconhecida fica (o serviço foi prestado); a perda entra como despesa. A chamada ao banco é feita antes.
     */
    public Cobranca baixarComoPerda(UUID id, String motivo, String autor) {
        Cobranca c = buscar(id);
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        if (c.status() == StatusDaCobranca.PENDENTE) {
            c.conferirVencimento(hoje, clock.instant());
        }
        Lancamento l = escrituracao.lancar(hoje, "Perda com cliente: " + c.descricao(), c.contratoNumero(),
                OrigemDoLancamento.PERDA, c.id(),
                List.of(Partida.debito(plano.doPapel(PapelDaConta.PERDAS_COM_CLIENTES).id(), c.saldo()),
                        Partida.credito(plano.doPapel(PapelDaConta.CLIENTES).id(), c.saldo())), autor);
        c.baixarComoPerda(hoje, motivo, l.id(), autor, clock.instant());
        return cobrancas.salvar(c, false);
    }

    private Conta destino(Cobranca c, UUID contaId) {
        Conta destino = contaId == null ? plano.doPapel(c.gateway() == Gateway.ASAAS ? PapelDaConta.BANCO_COBRANCA
                : PapelDaConta.BANCO_PADRAO) : plano.buscar(contaId);
        if (!destino.disponibilidade()) {
            throw new RegraContabilException("O recebimento precisa entrar numa conta de caixa ou banco");
        }
        return destino;
    }

    private Cobranca baixar(Cobranca c, LocalDate data, BigDecimal recebido, BigDecimal tarifa, Conta destino,
                            String autor) {
        if (!c.status().emAberto()) {
            throw new IllegalStateException("A cobrança já está " + c.status().name().toLowerCase(PT_BR));
        }
        BigDecimal valorRecebido = Dinheiro.positivo(recebido, "Valor recebido");
        BigDecimal t = tarifa == null ? Dinheiro.ZERO : Dinheiro.naoNegativo(tarifa, "Tarifa");
        if (t.compareTo(valorRecebido) >= 0) {
            throw new IllegalArgumentException("A tarifa precisa ser menor que o valor recebido");
        }
        List<Partida> partidas = new ArrayList<>();
        partidas.add(Partida.debito(destino.id(), valorRecebido.subtract(t)));
        if (t.signum() > 0) {
            partidas.add(Partida.debito(plano.doPapel(PapelDaConta.TARIFAS).id(), t));
        }
        partidas.add(Partida.credito(plano.doPapel(PapelDaConta.CLIENTES).id(), c.saldo()));
        BigDecimal diferenca = valorRecebido.subtract(c.saldo());
        if (diferenca.signum() > 0) {
            partidas.add(Partida.credito(plano.doPapel(PapelDaConta.JUROS_RECEBIDOS).id(), diferenca));
        } else if (diferenca.signum() < 0) {
            partidas.add(Partida.debito(plano.doPapel(PapelDaConta.DESCONTOS).id(), diferenca.negate()));
        }
        Lancamento l = escrituracao.lancar(data, "Recebimento: " + c.descricao(), c.contratoNumero(),
                OrigemDoLancamento.RECEBIMENTO, c.id(), partidas, autor);
        c.receber(data, valorRecebido, t, l.id(), autor, clock.instant());
        return cobrancas.salvar(c, false);
    }

    /**
     * Cancela e estorna a receita reconhecida. A chamada ao banco (se a cobrança está lá) é feita antes, por quem
     * chama.
     */
    public Cobranca cancelar(UUID id, String motivo, String autor) {
        Cobranca c = buscar(id);
        c.cancelar(motivo, autor, clock.instant());
        if (c.lancamentoEmissaoId() != null) {
            escrituracao.estornar(c.lancamentoEmissaoId(), CalendarioDeFaturamento.hoje(clock),
                    "cobrança cancelada: " + motivo, autor);
        }
        return cobrancas.salvar(c, false);
    }

    /** O banco informou mudança (consulta diária ou webhook). Devolve o que mudou, para o resumo. */
    public Optional<StatusDaCobranca> aplicarSituacao(UUID id, Situacao s) {
        Cobranca c = buscar(id);
        if (!c.status().emAberto()) {
            return Optional.empty();
        }
        switch (s.status()) {
            case RECEBIDA -> {
                BigDecimal pago = s.valorPago() == null ? c.valor() : s.valorPago();
                BigDecimal liquido = s.valorLiquido() == null ? pago : s.valorLiquido();
                BigDecimal tarifa = pago.subtract(liquido).max(BigDecimal.ZERO);
                // Pagamento avisado depois do fechamento do período entra no primeiro dia aberto.
                LocalDate pagoEm = escrituracao.dataAberta(s.pagoEm() == null ? CalendarioDeFaturamento.hoje(clock)
                        : s.pagoEm());
                baixar(c, pagoEm, pago, Dinheiro.duasCasas(tarifa),
                        plano.doPapel(PapelDaConta.BANCO_COBRANCA), "sistema");
                return Optional.of(StatusDaCobranca.RECEBIDA);
            }
            case CANCELADA -> {
                cancelar(id, "Cancelada no banco de cobrança", "sistema");
                return Optional.of(StatusDaCobranca.CANCELADA);
            }
            case VENCIDA -> {
                LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
                boolean mudou = c.conferirVencimento(hoje.isAfter(c.vencimento()) ? hoje : c.vencimento().plusDays(1),
                        clock.instant());
                if (mudou) {
                    cobrancas.salvar(c, false);
                    return Optional.of(StatusDaCobranca.VENCIDA);
                }
                return Optional.empty();
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    @Transactional(readOnly = true)
    public Optional<Cobranca> porIdExterno(Gateway gateway, String idExterno) {
        return cobrancas.porIdExterno(gateway, idExterno);
    }

    @Transactional(readOnly = true)
    public List<Cobranca> noBanco(Gateway gateway) {
        return cobrancas.emAberto().stream().filter(c -> c.gateway() == gateway && c.idExterno() != null).toList();
    }

    /** Pendentes que passaram do vencimento viram vencidas (inadimplência). */
    public int conferirVencimentos(LocalDate hoje) {
        int vencidas = 0;
        Instant agora = clock.instant();
        for (Cobranca c : cobrancas.emAberto()) {
            if (c.conferirVencimento(hoje, agora)) {
                cobrancas.salvar(c, false);
                vencidas++;
            }
        }
        return vencidas;
    }

    // ---------------------------------------------------------------- adimplência

    /**
     * Situação de cada cliente com cobrança nos últimos 12 meses ou em aberto: inadimplente se tem alguma vencida.
     */
    public record SituacaoDoCliente(UUID empresaId, String razaoSocial, boolean inadimplente, BigDecimal emAberto,
                                    BigDecimal vencido, int cobrancasVencidas, long maiorAtrasoDias,
                                    LocalDate proximoVencimento, BigDecimal recebido12Meses,
                                    LocalDate ultimoRecebimento) {
    }

    @Transactional(readOnly = true)
    public List<SituacaoDoCliente> adimplencia(LocalDate hoje) {
        List<Cobranca> lista = new ArrayList<>(cobrancas.listar(new CobrancaRepositorio.Filtro(null, null,
                hoje.minusMonths(12), null, 20_000)));
        Map<UUID, Cobranca> vistos = new HashMap<>();
        lista.forEach(c -> vistos.put(c.id(), c));
        cobrancas.emAberto().forEach(c -> vistos.putIfAbsent(c.id(), c));
        Map<UUID, List<Cobranca>> porEmpresa = new HashMap<>();
        vistos.values().forEach(c -> porEmpresa.computeIfAbsent(c.empresaId(), k -> new ArrayList<>()).add(c));
        Map<UUID, String> nomes = empresas.razoesSociais(porEmpresa.keySet());
        List<SituacaoDoCliente> resultado = new ArrayList<>();
        porEmpresa.forEach((empresaId, cs) -> {
            BigDecimal aberto = Dinheiro.ZERO;
            BigDecimal vencido = Dinheiro.ZERO;
            BigDecimal recebido = Dinheiro.ZERO;
            int qtdVencidas = 0;
            long maiorAtraso = 0;
            LocalDate proximo = null;
            LocalDate ultimo = null;
            for (Cobranca c : cs) {
                if (c.status().emAberto()) {
                    aberto = aberto.add(c.saldo());
                    long atraso = c.diasDeAtraso(hoje);
                    if (atraso > 0) {
                        vencido = vencido.add(c.saldo());
                        qtdVencidas++;
                        maiorAtraso = Math.max(maiorAtraso, atraso);
                    } else if (proximo == null || c.vencimento().isBefore(proximo)) {
                        proximo = c.vencimento();
                    }
                } else if (c.status() == StatusDaCobranca.RECEBIDA) {
                    if (c.recebidaEm() != null && !c.recebidaEm().isBefore(hoje.minusMonths(12))) {
                        recebido = recebido.add(c.valorRecebido()).add(c.valorBaixado());
                    }
                    if (ultimo == null || (c.recebidaEm() != null && c.recebidaEm().isAfter(ultimo))) {
                        ultimo = c.recebidaEm();
                    }
                }
            }
            resultado.add(new SituacaoDoCliente(empresaId, nomes.get(empresaId), qtdVencidas > 0, aberto, vencido,
                    qtdVencidas, maiorAtraso, proximo, recebido, ultimo));
        });
        resultado.sort(Comparator.comparing(SituacaoDoCliente::inadimplente).reversed()
                .thenComparing(SituacaoDoCliente::maiorAtrasoDias, Comparator.reverseOrder())
                .thenComparing(s -> s.razaoSocial() == null ? "" : s.razaoSocial()));
        return resultado;
    }

    private static String mesPorExtenso(YearMonth m) {
        return m.getMonth().getDisplayName(TextStyle.FULL, PT_BR) + "/" + m.getYear();
    }
}

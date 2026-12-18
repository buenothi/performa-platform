package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.ExercicioService;
import br.com.performacloud.platform.core.financeiro.internal.dominio.AtividadeDoFluxo;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ClasseDre;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Conta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Despesa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Partida;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PlanoDeContas;

/** Corpos de requisição e resposta da API do financeiro e utilidades do adaptador web. */
final class Json {

    private Json() {
    }

    static String autor(Jwt jwt) {
        return jwt.getSubject();
    }

    static String etag(long versao) {
        return "\"" + versao + "\"";
    }

    static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException | NullPointerException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    static <E extends Enum<E>> E enumeracao(Class<E> tipo, String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(tipo, valor.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(campo + " inválido: " + valor);
        }
    }

    // ---------------------------------------------------------------- plano de contas

    record ContaRequest(UUID contaPaiId, String codigo, String tipo, String nome, String natureza,
                        Boolean disponibilidade, String classeDre, String atividadeFluxo, String descricao,
                        Boolean ativa) {

        Conta.Dados dados() {
            return new Conta.Dados(nome, enumeracao(br.com.performacloud.platform.core.financeiro.internal.dominio.Natureza.class, natureza, "Natureza"),
                    Boolean.TRUE.equals(disponibilidade), enumeracao(ClasseDre.class, classeDre, "Linha da DRE"),
                    enumeracao(AtividadeDoFluxo.class, atividadeFluxo, "Atividade do fluxo de caixa"), descricao);
        }
    }

    record PapelRequest(UUID contaId) {
    }

    /**
     * @param classeDreEfetiva     a da conta ou herdada da mãe (só contas de resultado)
     * @param atividadeFluxoEfetiva a da conta ou herdada
     * @param saldo                saldo na natureza da conta até hoje (só quando pedido)
     */
    record ContaResponse(UUID id, String codigo, String nome, String grupo, String tipo, String natureza,
                         UUID contaPaiId, int nivel, String papel, boolean disponibilidade, String classeDre,
                         String atividadeFluxo, String classeDreEfetiva, String atividadeFluxoEfetiva,
                         String descricao, boolean ativa, BigDecimal saldo, long versao) {

        static ContaResponse de(Conta c, PlanoDeContas plano, Map<UUID, BigDecimal> saldos) {
            return new ContaResponse(c.id(), c.codigo(), c.nome(), c.grupo().name(), c.tipo().name(),
                    c.natureza().name(), c.contaPaiId(), c.nivel(), Json.nome(c.papel()), c.disponibilidade(),
                    Json.nome(c.classeDre()), Json.nome(c.atividadeFluxo()),
                    c.grupo().resultado() ? plano.classeDre(c.id()).name() : null, plano.atividade(c.id()).name(),
                    c.descricao(), c.ativa(), saldos == null ? null : saldos.getOrDefault(c.id(), BigDecimal.ZERO.setScale(2)),
                    c.versao());
        }
    }

    // ---------------------------------------------------------------- lançamentos

    record PartidaRequest(UUID contaId, String lado, BigDecimal valor) {

        Partida partida() {
            return new Partida(contaId, enumeracao(br.com.performacloud.platform.core.financeiro.internal.dominio.Lado.class, lado, "Débito ou crédito"), valor);
        }
    }

    record LancamentoRequest(LocalDate data, String historico, String documento, List<PartidaRequest> partidas) {

        List<Partida> lista() {
            if (partidas == null) {
                return List.of();
            }
            return partidas.stream().map(PartidaRequest::partida).toList();
        }
    }

    record EstornoRequest(LocalDate data, String motivo) {
    }

    record PartidaResponse(UUID contaId, String contaCodigo, String contaNome, String lado, BigDecimal valor) {
    }

    record LancamentoResponse(UUID id, long numero, LocalDate data, String historico, String documento, String origem,
                              UUID origemId, UUID estornoDe, UUID estornadoPor, BigDecimal valor,
                              List<PartidaResponse> partidas, Instant criadoEm, String criadoPor) {

        static LancamentoResponse de(Lancamento l, PlanoDeContas plano) {
            return new LancamentoResponse(l.id(), l.numero() == null ? 0 : l.numero(), l.data(), l.historico(),
                    l.documento(), l.origem().name(), l.origemId(), l.estornoDe(), l.estornadoPor(), l.total(),
                    l.partidas().stream().map(p -> {
                        Conta c = plano.conta(p.contaId()).orElse(null);
                        return new PartidaResponse(p.contaId(), c == null ? null : c.codigo(),
                                c == null ? null : c.nome(), p.lado().name(), p.valor());
                    }).toList(), l.criadoEm(), l.criadoPor());
        }
    }

    // ---------------------------------------------------------------- cobranças

    record CobrancaRequest(UUID empresaId, String descricao, BigDecimal valor, LocalDate vencimento,
                           LocalDate competencia, String forma, UUID contaReceitaId, Boolean enviarAoBanco) {
    }

    record ReceberRequest(LocalDate data, BigDecimal valorRecebido, BigDecimal tarifa, UUID contaId) {
    }

    record MotivoRequest(String motivo) {
    }

    record CobrancaResponse(UUID id, UUID empresaId, String empresaNome, UUID contratoId, String contratoNumero,
                            String tipo, LocalDate competencia, String descricao, BigDecimal valor, LocalDate vencimento,
                            String status, long diasDeAtraso, String forma, String gateway, String idExterno,
                            String linkPagamento, Instant enviadaEm, String erroEnvio, LocalDate recebidaEm,
                            BigDecimal valorRecebido, BigDecimal tarifa, String motivoCancelamento,
                            UUID lancamentoEmissaoId, UUID lancamentoBaixaId, Instant criadoEm, long versao,
                            BigDecimal valorBaixado, BigDecimal saldo, NotaResumo nota) {

        static CobrancaResponse de(Cobranca c, String empresaNome, LocalDate hoje) {
            return de(c, empresaNome, hoje, null);
        }

        static CobrancaResponse de(Cobranca c, String empresaNome, LocalDate hoje, NotaFiscal nota) {
            return new CobrancaResponse(c.id(), c.empresaId(), empresaNome, c.contratoId(), c.contratoNumero(),
                    c.tipo().name(), c.competencia(), c.descricao(), c.valor(), c.vencimento(), c.status().name(),
                    c.diasDeAtraso(hoje), c.forma().name(), c.gateway().name(), c.idExterno(), c.linkPagamento(),
                    c.enviadaEm(), c.erroEnvio(), c.recebidaEm(), c.valorRecebido(), c.tarifa(),
                    c.motivoCancelamento(), c.lancamentoEmissaoId(), c.lancamentoBaixaId(), c.criadoEm(), c.versao(),
                    c.valorBaixado(), c.saldo(), NotaResumo.de(nota));
        }
    }

    /** A nota que acompanha a cobrança (a que não foi cancelada). */
    record NotaResumo(UUID id, String status, String numero, LocalDate emitidaEm, String pdfUrl, String erro) {

        static NotaResumo de(NotaFiscal n) {
            return n == null ? null
                    : new NotaResumo(n.id(), n.status().name(), n.numero(), n.emitidaEm(), n.pdfUrl(), n.erro());
        }
    }

    // ---------------------------------------------------------------- notas fiscais

    record NotaFiscalResponse(UUID id, UUID cobrancaId, UUID empresaId, String empresaNome, String status,
                              BigDecimal valor, String descricao, LocalDate competencia, String gateway,
                              String idExterno, String numero, String codigoVerificacao, String pdfUrl, String xmlUrl,
                              LocalDate emitidaEm, String erro, String motivoCancelamento, UUID lancamentoTributosId,
                              Instant criadoEm, String criadoPor, Instant atualizadoEm) {

        static NotaFiscalResponse de(NotaFiscal n, String empresaNome) {
            return new NotaFiscalResponse(n.id(), n.cobrancaId(), n.empresaId(), empresaNome, n.status().name(),
                    n.valor(), n.descricao(), n.competencia(), n.gateway().name(), n.idExterno(), n.numero(),
                    n.codigoVerificacao(), n.pdfUrl(), n.xmlUrl(), n.emitidaEm(), n.erro(), n.motivoCancelamento(),
                    n.lancamentoTributosId(), n.criadoEm(), n.criadoPor(), n.atualizadoEm());
        }
    }

    record ConfiguracaoNfseJson(Boolean ativa, String emitirQuando, LocalDate emitirDesde, String servicoMunicipalId,
                                String servicoMunicipalCodigo, String servicoMunicipalNome, String descricaoServico,
                                String observacoes, BigDecimal iss, BigDecimal pis, BigDecimal cofins, BigDecimal csll,
                                BigDecimal ir, BigDecimal inss, String nbsCodigo, String situacaoTributaria,
                                String classificacaoTributaria, String indicadorOperacao, Boolean provisionarTributos,
                                BigDecimal aliquotaProvisao, Boolean emissorConfigurado, Instant atualizadoEm,
                                String atualizadoPor, Long versao) {

        static ConfiguracaoNfseJson de(ConfiguracaoNfse c, boolean emissor) {
            return new ConfiguracaoNfseJson(c.ativa(), c.emitirQuando().name(), c.emitirDesde(),
                    c.servicoMunicipalId(), c.servicoMunicipalCodigo(), c.servicoMunicipalNome(), c.descricaoServico(),
                    c.observacoes(), c.iss(), c.pis(), c.cofins(), c.csll(), c.ir(), c.inss(), c.nbsCodigo(),
                    c.situacaoTributaria(), c.classificacaoTributaria(), c.indicadorOperacao(),
                    c.provisionarTributos(), c.aliquotaProvisao(), emissor, c.atualizadoEm(), c.atualizadoPor(),
                    c.versao());
        }

        ConfiguracaoNfse configuracao(long versao) {
            return new ConfiguracaoNfse(Boolean.TRUE.equals(ativa),
                    enumeracao(ConfiguracaoNfse.MomentoDaNota.class, emitirQuando, "Quando emitir"), emitirDesde,
                    servicoMunicipalId, servicoMunicipalCodigo, servicoMunicipalNome, descricaoServico, observacoes,
                    iss, pis, cofins, csll, ir, inss, nbsCodigo, situacaoTributaria, classificacaoTributaria,
                    indicadorOperacao, Boolean.TRUE.equals(provisionarTributos), aliquotaProvisao, null, null,
                    versao);
        }
    }

    // ---------------------------------------------------------------- fechamento

    record BloqueioRequest(LocalDate ate) {
    }

    record FechamentoResponse(LocalDate bloqueadoAte, List<ExercicioService.SituacaoDoExercicio> exercicios) {

        static FechamentoResponse de(ExercicioService.Fechamento f) {
            return new FechamentoResponse(f.bloqueadoAte().orElse(null), f.exercicios());
        }
    }

    // ---------------------------------------------------------------- despesas

    record DespesaRequest(String descricao, String fornecedor, String documento, UUID contaId, LocalDate competencia,
                          LocalDate vencimento, BigDecimal valor, String observacoes, LocalDate pagaEm,
                          UUID contaPagamentoId) {

        Despesa.Dados dados() {
            return new Despesa.Dados(descricao, fornecedor, documento, contaId, competencia, vencimento, valor,
                    observacoes);
        }
    }

    record PagarRequest(LocalDate data, UUID contaId) {
    }

    record DespesaResponse(UUID id, String descricao, String fornecedor, String documento, UUID contaId,
                           String contaCodigo, String contaNome, LocalDate competencia, LocalDate vencimento,
                           BigDecimal valor, String status, boolean atrasada, LocalDate pagaEm, UUID contaPagamentoId,
                           String observacoes, UUID lancamentoRegistroId, UUID lancamentoPagamentoId,
                           Instant criadoEm, long versao) {

        static DespesaResponse de(Despesa d, PlanoDeContas plano, LocalDate hoje) {
            Conta c = plano.conta(d.contaId()).orElse(null);
            return new DespesaResponse(d.id(), d.descricao(), d.fornecedor(), d.documento(), d.contaId(),
                    c == null ? null : c.codigo(), c == null ? null : c.nome(), d.competencia(), d.vencimento(),
                    d.valor(), d.status().name(),
                    d.status() == br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaDespesa.PENDENTE && d.vencimento().isBefore(hoje), d.pagaEm(),
                    d.contaPagamentoId(), d.observacoes(), d.lancamentoRegistroId(), d.lancamentoPagamentoId(),
                    d.criadoEm(), d.versao());
        }
    }

    // ---------------------------------------------------------------- configuração

    record ConfiguracaoJson(Integer diaVencimento, Integer antecedenciaDias, String forma, BigDecimal multaPercentual,
                            BigDecimal jurosMensal, LocalDate faturarDesde, Boolean envioAutomatico,
                            Boolean bancoConfigurado, Instant atualizadoEm, String atualizadoPor, Long versao) {

        static ConfiguracaoJson de(br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira c, boolean banco) {
            return new ConfiguracaoJson(c.diaVencimento(), c.antecedenciaDias(), c.forma().name(),
                    c.multaPercentual(), c.jurosMensal(), c.faturarDesde(), c.envioAutomatico(), banco,
                    c.atualizadoEm(), c.atualizadoPor(), c.versao());
        }

        br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira configuracao(long versao) {
            if (diaVencimento == null || antecedenciaDias == null) {
                throw new IllegalArgumentException("Informe o dia de vencimento e a antecedência");
            }
            return new br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira(
                    diaVencimento, antecedenciaDias,
                    enumeracao(br.com.performacloud.platform.core.financeiro.internal.dominio.FormaDePagamento.class, forma, "Forma de pagamento"), multaPercentual, jurosMensal,
                    faturarDesde, Boolean.TRUE.equals(envioAutomatico), null, null, versao);
        }
    }

    private static String nome(Enum<?> e) {
        return e == null ? null : e.name();
    }
}

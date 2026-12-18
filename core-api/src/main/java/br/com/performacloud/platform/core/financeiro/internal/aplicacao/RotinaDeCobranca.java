package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.FalhaNoGateway;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.Situacao;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal.SituacaoDaNota;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaNota;

/**
 * A rotina diária do contas a receber e o que fala com o banco de cobrança. Fica fora de transação: cada passo no
 * banco de dados é uma transação curta da {@link CobrancaService}, e as chamadas HTTP ficam entre elas.
 */
@Service
public class RotinaDeCobranca {

    private static final Logger LOG = LoggerFactory.getLogger(RotinaDeCobranca.class);

    private final CobrancaService cobrancas;
    private final NotaFiscalService notas;
    private final List<GatewayDeCobranca> gateways;
    private final List<EmissorDeNotas> emissores;
    private final ConfiguracaoFinanceiraService configuracao;
    private final Clock clock;

    RotinaDeCobranca(CobrancaService cobrancas, NotaFiscalService notas, List<GatewayDeCobranca> gateways,
                     List<EmissorDeNotas> emissores, ConfiguracaoFinanceiraService configuracao, Clock clock) {
        this.cobrancas = cobrancas;
        this.notas = notas;
        this.configuracao = configuracao;
        this.gateways = gateways;
        this.emissores = emissores;
        this.clock = clock;
    }

    /** O que a rotina fez, para o log e para o botão "Rodar agora". */
    public record Resumo(int geradas, int enviadas, int errosDeEnvio, int recebidas, int canceladas, int vencidas,
                         boolean bancoConfigurado, int notasEmitidas, int notasComErro) {
    }

    /** Faturar os contratos, enviar ao banco, buscar os pagamentos e marcar os vencidos. */
    public Resumo executar() {
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        Optional<GatewayDeCobranca> banco = banco();
        int geradas = cobrancas.faturarContratos(hoje, banco.map(GatewayDeCobranca::tipo));
        int enviadas = 0;
        int erros = 0;
        int recebidas = 0;
        int canceladas = 0;
        if (banco.isPresent()) {
            for (UUID id : cobrancas.aguardandoEnvio()) {
                if (enviar(banco.get(), id)) {
                    enviadas++;
                } else {
                    erros++;
                }
            }
            for (Cobranca c : cobrancas.noBanco(banco.get().tipo())) {
                try {
                    Optional<StatusDaCobranca> mudou = cobrancas.aplicarSituacao(c.id(),
                            banco.get().consultar(c.idExterno()));
                    if (mudou.filter(s -> s == StatusDaCobranca.RECEBIDA).isPresent()) {
                        recebidas++;
                    } else if (mudou.filter(s -> s == StatusDaCobranca.CANCELADA).isPresent()) {
                        canceladas++;
                    }
                } catch (FalhaNoGateway e) {
                    LOG.warn("Não consegui consultar a cobrança {} no banco: {}", c.id(), e.getMessage());
                }
            }
        }
        int vencidas = cobrancas.conferirVencimentos(hoje);
        int notasEmitidas = 0;
        int notasComErro = 0;
        Optional<EmissorDeNotas> emissor = emissor();
        if (emissor.isPresent()) {
            sincronizarNotas();
            for (UUID cobrancaId : notas.pendentesDeEmissao()) {
                if (emitirNota(emissor.get(), cobrancaId, "sistema").status() == StatusDaNota.ERRO) {
                    notasComErro++;
                } else {
                    notasEmitidas++;
                }
            }
        }
        return new Resumo(geradas, enviadas, erros, recebidas, canceladas, vencidas, banco.isPresent(), notasEmitidas,
                notasComErro);
    }

    // ---------------------------------------------------------------- notas fiscais

    /** Emite (ou reenvia, depois de um erro) a NFS-e da cobrança. A nota volta com erro se o emissor recusar. */
    public NotaFiscal emitirNota(UUID cobrancaId, String autor) {
        EmissorDeNotas emissor = emissor().orElseThrow(() -> new IllegalStateException(
                "Nenhum emissor de notas configurado: ligue o Asaas em Configurações > Integrações"));
        return emitirNota(emissor, cobrancaId, autor);
    }

    private NotaFiscal emitirNota(EmissorDeNotas emissor, UUID cobrancaId, String autor) {
        NotaFiscal nota = notas.preparar(cobrancaId, emissor.tipo(), autor);
        try {
            Cobranca c = cobrancas.buscar(cobrancaId);
            boolean noMesmoBanco = c.gateway() == emissor.tipo() && c.idExterno() != null;
            String cliente = noMesmoBanco ? null : clienteNoEmissor(emissor.tipo(), c.empresaId());
            EmissorDeNotas.Pedido pedido = new EmissorDeNotas.Pedido(nota.id().toString(),
                    noMesmoBanco ? c.idExterno() : null, cliente, nota.valor(), nota.descricao(),
                    CalendarioDeFaturamento.hoje(clock));
            return notas.registrarSituacao(nota.id(), emissor.emitir(pedido, notas.configuracao()));
        } catch (FalhaNoGateway e) {
            LOG.warn("NFS-e da cobrança {} não foi emitida: {}", cobrancaId, e.getMessage());
            return notas.registrarFalha(nota.id(), e.getMessage());
        }
    }

    /** Cobrança avulsa (sem boleto no banco) também tem nota: o tomador é cadastrado no banco como cliente. */
    private String clienteNoEmissor(Gateway tipo, UUID empresaId) {
        Optional<String> existente = cobrancas.clienteNoGateway(empresaId, tipo);
        if (existente.isPresent()) {
            return existente.get();
        }
        GatewayDeCobranca banco = gateway(tipo).orElseThrow(() -> new FalhaNoGateway(
                "O emissor de notas precisa do cadastro do cliente no banco " + tipo));
        String id = banco.cadastrarCliente(cobrancas.pagador(empresaId));
        cobrancas.guardarClienteNoGateway(empresaId, tipo, id);
        return id;
    }

    /** Busca no emissor a situação das notas agendadas e em cancelamento. */
    public void sincronizarNotas() {
        for (NotaFiscal n : notas.emAndamento()) {
            Optional<EmissorDeNotas> emissor = emissor(n.gateway());
            if (emissor.isEmpty()) {
                continue;
            }
            try {
                SituacaoDaNota s = emissor.get().consultar(n.idExterno());
                if (s.status() != n.status() || s.numero() != null && n.numero() == null) {
                    notas.registrarSituacao(n.id(), s);
                }
            } catch (FalhaNoGateway e) {
                LOG.warn("Não consegui consultar a nota {} no emissor: {}", n.id(), e.getMessage());
            }
        }
    }

    /** Cancela a nota no emissor (a prefeitura confirma depois) e, se ela já tinha provisão, estorna quando cancelar. */
    public NotaFiscal cancelarNota(UUID notaId, String motivo, String autor) {
        NotaFiscal n = notas.buscar(notaId);
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Motivo do cancelamento obrigatório");
        }
        SituacaoDaNota resposta = null;
        if (n.idExterno() != null && n.status() != StatusDaNota.ERRO && n.status() != StatusDaNota.CANCELADA
                && n.status() != StatusDaNota.CANCELANDO) {
            resposta = emissor(n.gateway()).orElseThrow(() -> new IllegalStateException(
                    "O emissor desta nota não está configurado")).cancelar(n.idExterno());
        }
        NotaFiscal cancelada = notas.pedirCancelamento(notaId, motivo, autor);
        if (resposta != null && resposta.status() == StatusDaNota.CANCELADA) {
            cancelada = notas.registrarSituacao(notaId, resposta);
        }
        return cancelada;
    }

    /** Aviso de nota fiscal do emissor (webhook). Nota desconhecida é ignorada. */
    public boolean avisoDeNota(Gateway gateway, String token, String idExterno, SituacaoDaNota situacao) {
        Optional<GatewayDeCobranca> g = gateway(gateway);
        if (g.isEmpty() || !g.get().webhookAutentico(token)) {
            return false;
        }
        if (idExterno != null && situacao != null) {
            notas.porIdExterno(gateway, idExterno).ifPresent(n -> notas.registrarSituacao(n.id(), situacao));
        }
        return true;
    }

    public boolean emissorConfigurado() {
        return emissor().isPresent();
    }

    private Optional<EmissorDeNotas> emissor() {
        return emissores.stream().filter(EmissorDeNotas::configurado).findFirst();
    }

    private Optional<EmissorDeNotas> emissor(Gateway tipo) {
        return emissores.stream().filter(e -> e.tipo() == tipo).filter(EmissorDeNotas::configurado).findFirst()
                .or(() -> emissores.stream().filter(e -> e.tipo() == tipo).findFirst());
    }

    /** Depois de uma mudança na cobrança, emite a nota se a regra mandar emitir agora. Falha só vai para o log. */
    private void emitirSeForAHora(UUID cobrancaId) {
        try {
            if (emissor().isPresent() && notas.deveEmitirAgora(cobrancaId)) {
                emitirNota(cobrancaId, "sistema");
            }
        } catch (RuntimeException e) {
            LOG.warn("Não emiti a nota da cobrança {}: {}", cobrancaId, e.getMessage());
        }
    }

    /** Cancelamento da nota que acompanha uma cobrança cancelada. Falha só vai para o log (o time vê na lista). */
    private void cancelarNotaDa(UUID cobrancaId, String motivo, String autor) {
        notas.dasCobrancas(List.of(cobrancaId)).values().stream()
                .filter(n -> n.status() != StatusDaNota.CANCELADA && n.status() != StatusDaNota.CANCELANDO)
                .forEach(n -> {
                    try {
                        cancelarNota(n.id(), "Cobrança cancelada" + (motivo == null ? "" : ": " + motivo), autor);
                    } catch (RuntimeException e) {
                        LOG.warn("Não cancelei a nota {} da cobrança {}: {}", n.id(), cobrancaId, e.getMessage());
                    }
                });
    }

    /** Envia (ou reenvia, depois de um erro) uma cobrança ao banco de cobrança. */
    public Cobranca enviar(UUID id) {
        GatewayDeCobranca banco = banco().orElseThrow(() -> new IllegalStateException(
                "Nenhum banco de cobrança configurado: ligue o Asaas em Configurações > Integrações"));
        Cobranca c = cobrancas.buscar(id);
        if (c.gateway() != banco.tipo()) {
            cobrancas.passarParaOBanco(id, banco.tipo());
        }
        if (!enviar(banco, id)) {
            throw new FalhaNoGateway(cobrancas.buscar(id).erroEnvio());
        }
        return cobrancas.buscar(id);
    }

    private boolean enviar(GatewayDeCobranca banco, UUID id) {
        Cobranca c = cobrancas.buscar(id);
        if (!c.aguardandoEnvio()) {
            return true;
        }
        try {
            String cliente = cobrancas.clienteNoGateway(c.empresaId(), banco.tipo()).orElse(null);
            if (cliente == null) {
                cliente = banco.cadastrarCliente(cobrancas.pagador(c.empresaId()));
                cobrancas.guardarClienteNoGateway(c.empresaId(), banco.tipo(), cliente);
            }
            GatewayDeCobranca.Emitida emitida = banco.emitir(cliente, c, configuracao.carregar());
            cobrancas.marcarEnviada(id, emitida.idExterno(), emitida.link());
            return true;
        } catch (FalhaNoGateway e) {
            LOG.warn("Cobrança {} não foi ao banco: {}", id, e.getMessage());
            cobrancas.registrarErroDeEnvio(id, e.getMessage());
            return false;
        }
    }

    /** Cancela no banco (se estiver lá) e aqui, estornando a receita. */
    public Cobranca cancelar(UUID id, String motivo, String autor) {
        Cobranca c = cobrancas.buscar(id);
        if (c.motivoCancelamento() == null && (motivo == null || motivo.isBlank())) {
            throw new IllegalArgumentException("Motivo do cancelamento obrigatório");
        }
        if (c.idExterno() != null && c.status().emAberto()) {
            gateway(c.gateway()).ifPresent(g -> g.cancelar(c.idExterno()));
        }
        Cobranca cancelada = cobrancas.cancelar(id, motivo, autor);
        cancelarNotaDa(id, motivo, autor);
        return cancelada;
    }

    /**
     * Baixa como perda uma cobrança vencida que não vai ser paga: cancela no banco (para não cobrar mais o cliente) e
     * lança a perda. A nota, se houver, continua valendo: o serviço foi prestado.
     */
    public Cobranca baixarComoPerda(UUID id, String motivo, String autor) {
        Cobranca c = cobrancas.buscar(id);
        boolean vencida = c.status() == StatusDaCobranca.VENCIDA || c.status() == StatusDaCobranca.PENDENTE
                && c.vencimento().isBefore(CalendarioDeFaturamento.hoje(clock));
        if (!vencida) {
            throw new IllegalStateException("Só cobrança vencida pode ser baixada como perda");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Motivo da baixa obrigatório");
        }
        if (c.idExterno() != null) {
            gateway(c.gateway()).ifPresent(g -> g.cancelar(c.idExterno()));
        }
        return cobrancas.baixarComoPerda(id, motivo, autor);
    }

    /** Recebimento informado à mão; emite a nota se a regra for "no recebimento". */
    public Cobranca receber(UUID id, LocalDate data, java.math.BigDecimal valor, java.math.BigDecimal tarifa,
                            UUID contaId, String autor) {
        Cobranca c = cobrancas.receber(id, data, valor, tarifa, contaId, autor);
        emitirSeForAHora(id);
        return c;
    }

    /**
     * Aviso do banco (webhook). Token errado devolve falso; cobrança desconhecida é ignorada (o banco manda eventos de
     * tudo o que há na conta).
     */
    public boolean aviso(Gateway gateway, String token, String idExterno, Situacao situacao) {
        Optional<GatewayDeCobranca> g = gateway(gateway);
        if (g.isEmpty() || !g.get().webhookAutentico(token)) {
            return false;
        }
        if (idExterno != null && situacao != null) {
            cobrancas.porIdExterno(gateway, idExterno).ifPresent(c -> {
                cobrancas.aplicarSituacao(c.id(), situacao);
                emitirSeForAHora(c.id());
            });
        }
        return true;
    }

    public boolean bancoConfigurado() {
        return banco().isPresent();
    }

    private Optional<GatewayDeCobranca> banco() {
        return gateways.stream().filter(GatewayDeCobranca::configurado).findFirst();
    }

    private Optional<GatewayDeCobranca> gateway(Gateway tipo) {
        return gateways.stream().filter(g -> g.tipo() == tipo).filter(GatewayDeCobranca::configurado).findFirst()
                .or(() -> gateways.stream().filter(g -> g.tipo() == tipo).findFirst());
    }
}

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
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;

/**
 * A rotina diária do contas a receber e o que fala com o banco de cobrança. Fica fora de transação: cada passo no
 * banco de dados é uma transação curta da {@link CobrancaService}, e as chamadas HTTP ficam entre elas.
 */
@Service
public class RotinaDeCobranca {

    private static final Logger LOG = LoggerFactory.getLogger(RotinaDeCobranca.class);

    private final CobrancaService cobrancas;
    private final List<GatewayDeCobranca> gateways;
    private final ConfiguracaoFinanceiraService configuracao;
    private final Clock clock;

    RotinaDeCobranca(CobrancaService cobrancas, List<GatewayDeCobranca> gateways,
                     ConfiguracaoFinanceiraService configuracao, Clock clock) {
        this.cobrancas = cobrancas;
        this.configuracao = configuracao;
        this.gateways = gateways;
        this.clock = clock;
    }

    /** O que a rotina fez, para o log e para o botão "Rodar agora". */
    public record Resumo(int geradas, int enviadas, int errosDeEnvio, int recebidas, int canceladas, int vencidas,
                         boolean bancoConfigurado) {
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
        return new Resumo(geradas, enviadas, erros, recebidas, canceladas, vencidas, banco.isPresent());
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
        return cobrancas.cancelar(id, motivo, autor);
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
            cobrancas.porIdExterno(gateway, idExterno).ifPresent(c -> cobrancas.aplicarSituacao(c.id(), situacao));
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
        return gateways.stream().filter(g -> g.tipo() == tipo).findFirst();
    }
}

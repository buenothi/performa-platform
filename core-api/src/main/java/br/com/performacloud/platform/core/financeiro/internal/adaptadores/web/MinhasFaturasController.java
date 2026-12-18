package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.CobrancaService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.NotaFiscalService;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaNota;
import br.com.performacloud.platform.core.shared.TenantContext;

/**
 * Faturas da própria empresa, visão do cliente (Smart Cloud): boleto ou Pix das que estão em aberto e a NFS-e das
 * que já têm nota autorizada. A empresa vem do token; o RLS do banco garante o resto. Canceladas não aparecem, e a
 * baixa como perda (assunto interno) aparece como vencida.
 */
@RestController
@RequestMapping("/api/v1/minha-empresa/faturas")
class MinhasFaturasController {

    private final CobrancaService cobrancas;
    private final NotaFiscalService notas;
    private final Clock clock;

    MinhasFaturasController(CobrancaService cobrancas, NotaFiscalService notas, Clock clock) {
        this.cobrancas = cobrancas;
        this.notas = notas;
        this.clock = clock;
    }

    /**
     * @param linkPagamento só nas em aberto
     * @param nota          só a autorizada
     */
    record Fatura(UUID id, String descricao, LocalDate competencia, LocalDate vencimento, BigDecimal valor,
                  BigDecimal saldo, String status, long diasDeAtraso, String linkPagamento, LocalDate pagaEm,
                  NotaDaFatura nota) {
    }

    record NotaDaFatura(String numero, LocalDate emitidaEm, String codigoVerificacao, String pdfUrl, String xmlUrl) {
    }

    @GetMapping
    @PreAuthorize("hasAuthority('minha-empresa:financeiro')")
    List<Fatura> listar() {
        UUID empresa = TenantContext.exigir().tenantId();
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        List<Cobranca> lista = cobrancas.listar(null, empresa, null, null).stream()
                .filter(c -> c.empresaId().equals(empresa) && c.status() != StatusDaCobranca.CANCELADA)
                .sorted(Comparator.comparing(Cobranca::vencimento).reversed()).toList();
        Map<UUID, NotaFiscal> doCliente = notas.dasCobrancas(lista.stream().map(Cobranca::id).toList());
        return lista.stream().map(c -> fatura(c, doCliente.get(c.id()), hoje)).toList();
    }

    private static Fatura fatura(Cobranca c, NotaFiscal n, LocalDate hoje) {
        boolean perdida = c.status() == StatusDaCobranca.PERDIDA;
        String status = perdida ? StatusDaCobranca.VENCIDA.name() : c.status().name();
        boolean aberta = c.status().emAberto() || perdida;
        NotaDaFatura nota = n != null && n.status() == StatusDaNota.AUTORIZADA
                ? new NotaDaFatura(n.numero(), n.emitidaEm(), n.codigoVerificacao(), n.pdfUrl(), n.xmlUrl()) : null;
        return new Fatura(c.id(), c.descricao(), c.competencia(), c.vencimento(), c.valor(),
                aberta ? c.saldo() : BigDecimal.ZERO, status,
                aberta ? Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(c.vencimento(), hoje)) : 0,
                c.status().emAberto() ? c.linkPagamento() : null, c.status() == StatusDaCobranca.RECEBIDA
                        ? c.recebidaEm() : null, nota);
    }
}

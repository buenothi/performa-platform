package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.RelatorioService;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Balancete;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Balanco;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Dre;
import br.com.performacloud.platform.core.financeiro.internal.dominio.FluxoDeCaixa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Razao;

/** Livros e demonstrações contábeis. Período padrão: o mês corrente. */
@RestController
@RequestMapping("/api/v1/financeiro")
class RelatorioController {

    private final RelatorioService service;
    private final Clock clock;

    RelatorioController(RelatorioService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @GetMapping("/resumo")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    RelatorioService.Resumo resumo() {
        return service.resumo();
    }

    @GetMapping("/relatorios/livro-caixa")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    Razao livroCaixa(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate,
                     @RequestParam(required = false) UUID contaId) {
        return service.livroCaixa(inicio(de), fim(ate), contaId);
    }

    @GetMapping("/relatorios/razao")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    Razao razao(@RequestParam UUID contaId, @RequestParam(required = false) LocalDate de,
                @RequestParam(required = false) LocalDate ate) {
        return service.razao(contaId, inicio(de), fim(ate));
    }

    @GetMapping("/relatorios/balancete")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    Balancete balancete(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate,
                        @RequestParam(defaultValue = "false") boolean comZeradas) {
        return service.balancete(inicio(de), fim(ate), comZeradas);
    }

    @GetMapping("/relatorios/balanco")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    Balanco balanco(@RequestParam(required = false) LocalDate ate,
                    @RequestParam(defaultValue = "false") boolean comZeradas) {
        return service.balanco(ate == null ? CalendarioDeFaturamento.hoje(clock) : ate, comZeradas);
    }

    @GetMapping("/relatorios/dre")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    Dre dre(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate) {
        return service.dre(inicio(de), fim(ate));
    }

    @GetMapping("/relatorios/fluxo-de-caixa")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    FluxoDeCaixa fluxo(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate) {
        return service.fluxoDeCaixa(inicio(de), fim(ate));
    }

    private LocalDate inicio(LocalDate de) {
        return de == null ? CalendarioDeFaturamento.hoje(clock).withDayOfMonth(1) : de;
    }

    private LocalDate fim(LocalDate ate) {
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        return ate == null ? hoje.withDayOfMonth(hoje.lengthOfMonth()) : ate;
    }
}

package br.com.performacloud.platform.core.vendas.internal.adaptadores.web;

import java.time.Instant;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.vendas.internal.aplicacao.VendasService;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.PessoaJson;
import br.com.performacloud.platform.core.vendas.internal.dominio.Pessoa;
import br.com.performacloud.platform.core.vendas.internal.dominio.RodizioRepositorio.Participante;

/** Rodízio dos leads capturados (Vendas &gt; Captura): quem do time recebe, um de cada vez. */
@RestController
@RequestMapping("/api/v1/vendas/rodizio")
class RodizioController {

    private final VendasService service;

    RodizioController(VendasService service) {
        this.service = service;
    }

    record ParticipanteJson(String id, String nome, Instant ultimoLeadEm, boolean proximo) {
    }

    record RodizioJson(List<ParticipanteJson> participantes) {

        static RodizioJson de(List<Participante> lista) {
            // A vez é de quem recebeu há mais tempo (ou nunca), empate pela ordem: a mesma regra do repositório.
            Participante proximo = lista.stream().min((a, b) -> {
                if (a.ultimoLeadEm() == null || b.ultimoLeadEm() == null) {
                    return a.ultimoLeadEm() == null ? (b.ultimoLeadEm() == null ? 0 : -1) : 1;
                }
                return a.ultimoLeadEm().compareTo(b.ultimoLeadEm());
            }).orElse(null);
            return new RodizioJson(lista.stream().map(p -> new ParticipanteJson(p.pessoa().id(), p.pessoa().nome(),
                    p.ultimoLeadEm(), p == proximo)).toList());
        }
    }

    record RodizioRequest(List<PessoaJson> participantes) {
    }

    @GetMapping
    @PreAuthorize("hasAuthority('vendas:ler')")
    RodizioJson buscar() {
        return RodizioJson.de(service.rodizio());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('vendas:editar')")
    RodizioJson definir(@RequestBody RodizioRequest request) {
        List<Pessoa> pessoas = request.participantes() == null ? List.of()
                : request.participantes().stream().map(p -> new Pessoa(p.id(), p.nome())).toList();
        return RodizioJson.de(service.definirRodizio(pessoas));
    }
}

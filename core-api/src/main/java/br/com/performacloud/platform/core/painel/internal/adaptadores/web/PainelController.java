package br.com.performacloud.platform.core.painel.internal.adaptadores.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.painel.internal.aplicacao.PainelService;
import br.com.performacloud.platform.core.painel.internal.aplicacao.PainelService.EmpresaNoPainel;

/** Painel inicial do Service Manager: o que está parado e com quem. */
@RestController
@RequestMapping("/api/v1/painel")
class PainelController {

    private final PainelService service;

    PainelController(PainelService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('clientes:ler')")
    PainelResponse painel() {
        PainelService.Painel p = service.montar();
        Map<String, Long> porResponsavel = new java.util.TreeMap<>();
        p.porResponsavel().forEach((k, v) -> porResponsavel.put(k.name(), v));
        return new PainelResponse(p.geradoEm(), p.porEstagio(), porResponsavel,
                p.empresas().stream().map(EmpresaResponse::de).toList());
    }

    record PainelResponse(Instant geradoEm, Map<String, Long> porEstagio, Map<String, Long> porResponsavel,
                          List<EmpresaResponse> empresas) {
    }

    record EmpresaResponse(UUID id, String razaoSocial, String nomeFantasia, String estagio, Instant atualizadoEm,
                           long diasParada, List<String> pendencias, String comQuem, String proximoPasso) {

        static EmpresaResponse de(EmpresaNoPainel p) {
            var e = p.empresa();
            var s = p.situacao();
            return new EmpresaResponse(e.id(), e.razaoSocial(), e.nomeFantasia(), e.estagio(), e.atualizadoEm(),
                    s.diasParada(), s.pendencias(), s.comQuem().name(), s.proximoPasso().name());
        }
    }
}

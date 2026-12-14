package br.com.performacloud.platform.core.painel.internal.adaptadores.web;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import br.com.performacloud.platform.core.contratos.ResumoDoContrato;
import br.com.performacloud.platform.core.painel.internal.aplicacao.PainelService;
import br.com.performacloud.platform.core.painel.internal.aplicacao.PainelService.EmpresaNoPainel;
import br.com.performacloud.platform.core.painel.internal.dominio.Prazos;
import br.com.performacloud.platform.core.shared.Permissoes;

/** Painel inicial do Service Manager: aba Hoje ({@code GET /painel}) e aba Números ({@code GET /painel/numeros}). */
@RestController
@RequestMapping("/api/v1/painel")
class PainelController {

    /** Períodos que a aba Números oferece. */
    static final Set<Integer> PERIODOS = Set.of(7, 30, 90, 365);

    private final PainelService service;

    PainelController(PainelService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('clientes:ler')")
    PainelResponse painel() {
        PainelService.Painel p = service.montar();
        Map<String, Long> porResponsavel = new TreeMap<>();
        p.porResponsavel().forEach((k, v) -> porResponsavel.put(k.name(), v));
        return new PainelResponse(p.geradoEm(), new Limites(Prazos.DIAS_PARADA, Prazos.DIAS_SEM_ACEITE), p.porEstagio(),
                porResponsavel, p.empresas().stream().map(e -> EmpresaResponse.de(e, p.geradoEm())).toList());
    }

    @GetMapping("/numeros")
    @PreAuthorize("hasAuthority('clientes:ler')")
    NumerosResponse numeros(@RequestParam(defaultValue = "30") int dias, Authentication autenticacao) {
        if (!PERIODOS.contains(dias)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Período inválido: use 7, 30, 90 ou 365 dias");
        }
        boolean financeiro = autenticacao.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch(Permissoes.PAINEL_FINANCEIRO::equals);
        PainelService.Numeros n = service.numeros(dias, financeiro);
        var c = n.ciclo();
        return new NumerosResponse(n.geradoEm(), n.dias(), new Limites(Prazos.DIAS_PARADA, Prazos.DIAS_SEM_ACEITE),
                n.porEstagio(), c.tempoMedioPorEstagio(), c.entradasPorEstagio(), c.cicloMedioDias(), c.ciclosConcluidos(),
                n.pendencias(), n.noCiclo(), n.semResponsavel(), n.paradas(), n.contratos(), n.receita());
    }

    record Limites(int diasParada, int diasSemAceite) {
    }

    record PainelResponse(Instant geradoEm, Limites limites, Map<String, Long> porEstagio,
                          Map<String, Long> porResponsavel, List<EmpresaResponse> empresas) {
    }

    record ContratoResponse(UUID id, String numero, String status, Instant desde, long diasNoStatus,
                            LocalDate vigenciaInicio) {

        static ContratoResponse de(ResumoDoContrato c, Instant agora) {
            if (c == null) {
                return null;
            }
            long dias = Math.max(0, Duration.between(c.desde(), agora).toDays());
            return new ContratoResponse(c.id(), c.numero(), c.status(), c.desde(), dias, c.vigenciaInicio());
        }
    }

    record EmpresaResponse(UUID id, String razaoSocial, String nomeFantasia, String estagio, String responsavelId,
                           Instant atualizadoEm, long diasParada, List<String> pendencias, String comQuem,
                           String proximoPasso, ContratoResponse contrato) {

        static EmpresaResponse de(EmpresaNoPainel p, Instant agora) {
            var e = p.empresa();
            var s = p.situacao();
            return new EmpresaResponse(e.id(), e.razaoSocial(), e.nomeFantasia(), e.estagio(), e.responsavelId(),
                    e.atualizadoEm(), s.diasParada(), s.pendencias(), s.comQuem().name(), s.proximoPasso().name(),
                    ContratoResponse.de(p.contrato(), agora));
        }
    }

    record NumerosResponse(Instant geradoEm, int dias, Limites limites, Map<String, Long> porEstagio,
                           Map<String, Double> tempoMedioPorEstagio, Map<String, Long> entradasPorEstagio,
                           Double cicloMedioDias, long ciclosConcluidos, Map<String, Long> pendencias, long noCiclo,
                           long semResponsavel, long paradas, PainelService.ContratosEmNumeros contratos,
                           PainelService.Receita receita) {
    }

}

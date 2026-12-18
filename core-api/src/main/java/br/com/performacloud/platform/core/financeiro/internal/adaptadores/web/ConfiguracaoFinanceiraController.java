package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.ConfiguracaoJson;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.ConfiguracaoFinanceiraService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.RotinaDeCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira;

/** Regras do faturamento (Financeiro &gt; Configuração). */
@RestController
@RequestMapping("/api/v1/financeiro/configuracao")
class ConfiguracaoFinanceiraController {

    private final ConfiguracaoFinanceiraService service;
    private final RotinaDeCobranca rotina;

    ConfiguracaoFinanceiraController(ConfiguracaoFinanceiraService service, RotinaDeCobranca rotina) {
        this.service = service;
        this.rotina = rotina;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('financeiro:ler')")
    ResponseEntity<ConfiguracaoJson> carregar() {
        ConfiguracaoFinanceira c = service.carregar();
        return ResponseEntity.ok().eTag(Json.etag(c.versao())).body(ConfiguracaoJson.de(c, rotina.bancoConfigurado()));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    ResponseEntity<ConfiguracaoJson> salvar(@RequestHeader("If-Match") String ifMatch, @RequestBody ConfiguracaoJson r,
                                            @AuthenticationPrincipal Jwt jwt) {
        ConfiguracaoFinanceira c = service.salvar(r.configuracao(Json.versao(ifMatch)), Json.autor(jwt));
        return ResponseEntity.ok().eTag(Json.etag(c.versao())).body(ConfiguracaoJson.de(c, rotina.bancoConfigurado()));
    }
}

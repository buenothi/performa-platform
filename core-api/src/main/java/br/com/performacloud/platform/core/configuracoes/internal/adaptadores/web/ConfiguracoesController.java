package br.com.performacloud.platform.core.configuracoes.internal.adaptadores.web;

import java.time.Instant;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.configuracoes.internal.aplicacao.ConfiguracoesService;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.PerfilDaPerforma;
import jakarta.validation.constraints.NotBlank;

/** Ajustes centralizados do Service Manager. */
@RestController
@RequestMapping("/api/v1/configuracoes")
class ConfiguracoesController {

    private final ConfiguracoesService service;

    ConfiguracoesController(ConfiguracoesService service) {
        this.service = service;
    }

    @GetMapping("/dados-da-performa")
    @PreAuthorize("hasAuthority('configuracoes:ler')")
    ResponseEntity<DadosDaPerformaResponse> dados() {
        PerfilDaPerforma p = service.perfil();
        return ResponseEntity.ok().eTag("\"" + p.versao() + "\"").body(DadosDaPerformaResponse.de(p));
    }

    @PutMapping("/dados-da-performa")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<DadosDaPerformaResponse> salvar(@RequestHeader("If-Match") String ifMatch,
                                                   @RequestBody DadosDaPerformaRequest request) {
        PerfilDaPerforma p = service.salvarPerfil(versao(ifMatch), request.paraDominio());
        return ResponseEntity.ok().eTag("\"" + p.versao() + "\"").body(DadosDaPerformaResponse.de(p));
    }

    static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    record DadosDaPerformaRequest(@NotBlank String razaoSocial, String nomeFantasia, String cnpj, String endereco,
                                  String email, String telefone, String site) {

        PerfilDaPerforma.Dados paraDominio() {
            return new PerfilDaPerforma.Dados(razaoSocial, nomeFantasia, cnpj, endereco, email, telefone, site);
        }
    }

    /** {@code salvo=false}: ainda vale o que veio da variável de ambiente. */
    record DadosDaPerformaResponse(String razaoSocial, String nomeFantasia, String cnpj, String endereco, String email,
                                   String telefone, String site, long versao, boolean salvo, Instant atualizadoEm,
                                   String atualizadoPor) {

        static DadosDaPerformaResponse de(PerfilDaPerforma p) {
            return new DadosDaPerformaResponse(p.razaoSocial(), p.nomeFantasia(), p.cnpj(), p.endereco(), p.email(),
                    p.telefone(), p.site(), p.versao(), p.salvo(), p.atualizadoEm(), p.atualizadoPor());
        }
    }
}

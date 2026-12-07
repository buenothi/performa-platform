package br.com.performacloud.platform.core.clientes.internal;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.clientes.internal.ConsultaPublica.DadosCep;
import br.com.performacloud.platform.core.clientes.internal.ConsultaPublica.DadosCnpj;

/** Pré-preenchimento do cadastro por CNPJ e por CEP. */
@RestController
@RequestMapping("/api/v1/consultas")
class ConsultaController {

    private final ConsultaPublica consulta;

    ConsultaController(ConsultaPublica consulta) {
        this.consulta = consulta;
    }

    @GetMapping("/cnpj/{cnpj}")
    @PreAuthorize("hasAuthority('clientes:criar')")
    DadosCnpj cnpj(@PathVariable String cnpj) {
        return consulta.consultarCnpj(cnpj);
    }

    /** Liberado aos dois lados: o cliente também preenche endereço no Smart Cloud. */
    @GetMapping("/cep/{cep}")
    @PreAuthorize("hasAnyAuthority('clientes:editar', 'minha-empresa:editar')")
    DadosCep cep(@PathVariable String cep) {
        return consulta.consultarCep(cep);
    }
}

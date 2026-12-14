package br.com.performacloud.platform.core.clientes.internal.adaptadores.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCnpj;

/** Pré-preenchimento do cadastro por CNPJ e por CEP. */
@RestController
@RequestMapping("/api/v1/consultas")
class ConsultaController {

    private final ConsultasCadastrais consulta;

    ConsultaController(ConsultasCadastrais consulta) {
        this.consulta = consulta;
    }

    /** Time Performa: Nova empresa, Editar cadastro (clientes:editar) e Dados da Performa (configuracoes:editar). */
    @GetMapping("/cnpj/{cnpj}")
    @PreAuthorize("hasAnyAuthority('clientes:criar', 'clientes:editar', 'configuracoes:editar')")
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

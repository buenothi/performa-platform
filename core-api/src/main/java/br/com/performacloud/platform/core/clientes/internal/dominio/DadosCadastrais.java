package br.com.performacloud.platform.core.clientes.internal.dominio;

import java.util.List;

/** Dados que o cadastro aceita mudar (o documento não muda depois de criado). */
public record DadosCadastrais(String razaoSocial, String nomeFantasia, String inscricaoEstadual,
                              String inscricaoMunicipal, Segmento segmento, Porte porte, Integer qtdUsuarios,
                              Origem origem, List<Endereco> enderecos) {

    public DadosCadastrais {
        enderecos = enderecos == null ? List.of() : List.copyOf(enderecos);
    }

    /** Os mesmos dados com outra origem (o cliente não pode mudá-la). */
    public DadosCadastrais comOrigem(Origem outra) {
        return new DadosCadastrais(razaoSocial, nomeFantasia, inscricaoEstadual, inscricaoMunicipal, segmento, porte,
                qtdUsuarios, outra, enderecos);
    }
}

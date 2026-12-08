package br.com.performacloud.platform.core.clientes.internal.dominio;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Porta de saída: onde as empresas ficam guardadas. Não filtra por tenant: quem implementa conta com o
 * isolamento do armazenamento (Row Level Security no Postgres).
 */
public interface EmpresaRepositorio {

    Optional<Empresa> buscar(UUID id);

    boolean existe(UUID id);

    boolean existeDocumento(String documento);

    /** Razão social das empresas visíveis entre as pedidas. */
    Map<UUID, String> razoesSociais(Collection<UUID> ids);

    /**
     * Empresas em ordem de razão social.
     *
     * @param estagio filtro opcional
     * @param termo   texto em minúsculas buscado na razão social e no nome fantasia; {@code null} lista todas
     * @param prefixoDocumento início do documento, só dígitos; opcional
     */
    List<Empresa> listar(Estagio estagio, String termo, String prefixoDocumento, int limite);

    /**
     * Grava a empresa. Falha com {@code VersaoDesatualizadaException} se alguém a alterou depois da leitura.
     *
     * @return a empresa como ficou gravada, já com a versão nova
     */
    Empresa salvar(Empresa empresa);
}

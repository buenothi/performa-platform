package br.com.performacloud.platform.core.contatos.internal.dominio;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

/** Porta de saída: onde os contatos ficam guardados. O isolamento por tenant é do armazenamento (RLS). */
public interface ContatoRepositorio {

    /** Contatos ativos (não removidos) da empresa, em ordem de nome. */
    List<Contato> listarAtivos(UUID empresaId);

    /** Contato ativo da empresa. */
    Optional<Contato> buscarAtivo(UUID empresaId, UUID contatoId);

    /** Papéis (nomes) dos contatos ativos, agrupados por empresa. */
    Map<UUID, Set<String>> papeisPorEmpresa();

    /**
     * Grava o contato. Falha com {@code VersaoDesatualizadaException} se alguém o alterou depois da leitura.
     *
     * @return o contato como ficou gravado, já com a versão nova
     */
    Contato salvar(Contato contato);
}

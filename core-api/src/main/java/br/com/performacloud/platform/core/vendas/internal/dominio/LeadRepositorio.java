package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência dos leads, tarefas e interações. */
public interface LeadRepositorio {

    /** Filtros da lista do funil; nulos não filtram. {@code busca} procura no nome, empresa, e-mail e campanha. */
    record Filtro(EstagioDoLead estagio, Canal canal, String responsavelId, String busca, int limite) {
    }

    List<Lead> listar(Filtro filtro);

    Optional<Lead> buscar(UUID id);

    Optional<Lead> buscarPorIdExterno(Canal canal, String idExterno);

    /**
     * Lead ainda no funil (nem ganho nem perdido) com o mesmo WhatsApp ou o mesmo e-mail, o mais recente. Evita
     * lead repetido quando a pessoa preenche o formulário de novo. Nulos não procuram.
     */
    Optional<Lead> buscarEmAbertoPorContato(String whatsapp, String email);

    /** Grava e devolve com a versão nova. Lança {@code VersaoDesatualizadaException} se a versão não bater. */
    Lead salvar(Lead lead, boolean novo);

    List<Tarefa> tarefasDoLead(UUID leadId);

    /** Tarefas em aberto (de todos os leads), da mais atrasada à mais distante; {@code responsavelId} nulo = todas. */
    List<Tarefa> tarefasAbertas(String responsavelId, int limite);

    /** Próxima tarefa em aberto e quantas estão atrasadas, por lead, para os cartões do funil. */
    Map<UUID, ResumoDeTarefas> resumoDeTarefas(Collection<UUID> leadIds, Instant agora);

    record ResumoDeTarefas(Instant proximaEm, int abertas, int atrasadas) {
    }

    Optional<Tarefa> buscarTarefa(UUID id);

    Tarefa salvarTarefa(Tarefa tarefa, boolean nova);

    void excluirTarefa(UUID id);

    List<Interacao> interacoes(UUID leadId);

    void registrar(Interacao interacao);
}

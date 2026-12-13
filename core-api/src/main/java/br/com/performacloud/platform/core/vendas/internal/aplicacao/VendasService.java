package br.com.performacloud.platform.core.vendas.internal.aplicacao;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.vendas.CapturaDeLeads;
import br.com.performacloud.platform.core.vendas.LeadConvertido;
import br.com.performacloud.platform.core.vendas.internal.dominio.Canal;
import br.com.performacloud.platform.core.vendas.internal.dominio.EmpresaInexistenteException;
import br.com.performacloud.platform.core.vendas.internal.dominio.EstagioDoLead;
import br.com.performacloud.platform.core.vendas.internal.dominio.Interacao;
import br.com.performacloud.platform.core.vendas.internal.dominio.Lead;
import br.com.performacloud.platform.core.vendas.internal.dominio.LeadNaoEncontradoException;
import br.com.performacloud.platform.core.vendas.internal.dominio.LeadRepositorio;
import br.com.performacloud.platform.core.vendas.internal.dominio.LeadRepositorio.ResumoDeTarefas;
import br.com.performacloud.platform.core.vendas.internal.dominio.Pessoa;
import br.com.performacloud.platform.core.vendas.internal.dominio.Tarefa;
import br.com.performacloud.platform.core.vendas.internal.dominio.TarefaNaoEncontradaException;
import br.com.performacloud.platform.core.vendas.internal.dominio.TipoDeInteracao;

/**
 * Casos de uso do funil de vendas. Quem está agindo ({@code autor}) chega do adaptador web com o nome que veio no
 * token, para a linha do tempo mostrar quem fez sem consultar o Auth Server.
 */
@Service
@Transactional
public class VendasService implements CapturaDeLeads {

    private static final int LIMITE_PADRAO = 500;
    private static final ResumoDeTarefas SEM_TAREFAS = new ResumoDeTarefas(null, 0, 0);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final LeadRepositorio repositorio;
    private final Empresas empresas;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    VendasService(LeadRepositorio repositorio, Empresas empresas, ApplicationEventPublisher eventos, Clock clock) {
        this.repositorio = repositorio;
        this.empresas = empresas;
        this.eventos = eventos;
        this.clock = clock;
    }

    /** Lead com o resumo das tarefas dele, para o cartão do funil. */
    public record LeadNoFunil(Lead lead, ResumoDeTarefas tarefas) {
    }

    /** Tarefa com o nome do lead, para a lista de tarefas do time. */
    public record TarefaComLead(Tarefa tarefa, String leadNome, String leadEmpresa, EstagioDoLead leadEstagio) {
    }

    // ---------------------------------------------------------------- leads

    @Transactional(readOnly = true)
    public List<LeadNoFunil> listar(EstagioDoLead estagio, Canal canal, String responsavelId, String busca) {
        String termo = busca == null || busca.isBlank() ? null : busca.strip().toLowerCase(Locale.ROOT);
        List<Lead> leads = repositorio.listar(new LeadRepositorio.Filtro(estagio, canal,
                responsavelId == null || responsavelId.isBlank() ? null : responsavelId, termo, LIMITE_PADRAO));
        Map<UUID, ResumoDeTarefas> resumo = repositorio.resumoDeTarefas(leads.stream().map(Lead::id).toList(),
                clock.instant());
        return leads.stream().map(l -> new LeadNoFunil(l, resumo.getOrDefault(l.id(), SEM_TAREFAS))).toList();
    }

    @Transactional(readOnly = true)
    public Lead buscar(UUID id) {
        return repositorio.buscar(id).orElseThrow(() -> new LeadNaoEncontradoException(id));
    }

    /** Cadastro manual. Sem responsável informado, o lead fica com quem cadastrou. */
    public Lead criar(Lead.Dados dados, Pessoa responsavel, Pessoa autor) {
        Instant agora = clock.instant();
        Lead lead = Lead.novo(uuidV7(agora), dados, null, responsavel == null ? autor : responsavel, autor.id(), agora);
        Lead salvo = repositorio.salvar(lead, true);
        anotar(salvo.id(), TipoDeInteracao.CRIACAO, "Lead cadastrado (" + rotulo(salvo.canal()) + ")", autor, agora);
        return salvo;
    }

    public Lead atualizar(UUID id, long versaoEsperada, Lead.Dados dados, Pessoa responsavel, Pessoa autor) {
        Lead lead = buscarNaVersao(id, versaoEsperada);
        Instant agora = clock.instant();
        String antes = lead.responsavel() == null ? null : lead.responsavel().id();
        lead.atualizar(dados, autor.id(), agora);
        lead.atribuir(responsavel, autor.id(), agora);
        Lead salvo = repositorio.salvar(lead, false);
        String depois = responsavel == null ? null : responsavel.id();
        if (!Objects.equals(antes, depois)) {
            anotar(id, TipoDeInteracao.NOTA, responsavel == null ? "Lead ficou sem responsável"
                    : "Responsável: " + (responsavel.nome() == null ? "outra pessoa do time" : responsavel.nome()), autor, agora);
        }
        return salvo;
    }

    /** Muda o estágio (arrastar no funil). Perdido pede o motivo, que vai para a linha do tempo. */
    public Lead mover(UUID id, long versaoEsperada, EstagioDoLead estagio, String motivo, Pessoa autor) {
        Lead lead = buscarNaVersao(id, versaoEsperada);
        Instant agora = clock.instant();
        var anterior = lead.moverPara(estagio, motivo, autor.id(), agora);
        if (anterior.isEmpty()) {
            return lead;
        }
        Lead salvo = repositorio.salvar(lead, false);
        String texto = "Moveu de " + anterior.get().rotulo() + " para " + estagio.rotulo();
        if (estagio == EstagioDoLead.PERDIDO) {
            texto += ". Motivo: " + salvo.motivoPerda();
        }
        anotar(id, TipoDeInteracao.ESTAGIO, texto, autor, agora);
        return salvo;
    }

    /**
     * O time cadastrou a empresa a partir do lead (tela Nova empresa): liga os dois e marca o lead como Ganho.
     * A empresa é criada pelo módulo Clientes, que tem a consulta à Receita e as regras do cadastro.
     */
    public Lead converter(UUID id, UUID empresaId, Pessoa autor) {
        Lead lead = buscar(id);
        if (empresaId == null || !empresas.existe(empresaId)) {
            throw new EmpresaInexistenteException(empresaId);
        }
        Instant agora = clock.instant();
        lead.converter(empresaId, autor.id(), agora);
        Lead salvo = repositorio.salvar(lead, false);
        String nome = empresas.razoesSociais(List.of(empresaId)).getOrDefault(empresaId, "empresa cadastrada");
        anotar(id, TipoDeInteracao.CONVERSAO, "Virou cliente: " + nome, autor, agora);
        eventos.publishEvent(new LeadConvertido(UUID.randomUUID(), id, empresaId, salvo.canal().name(),
                salvo.campanha(), autor.id(), agora));
        return salvo;
    }

    @Override
    public UUID registrar(LeadCapturado capturado) {
        Canal canal = canal(capturado.canal());
        if (capturado.idExterno() != null && !capturado.idExterno().isBlank()) {
            var existente = repositorio.buscarPorIdExterno(canal, capturado.idExterno().strip());
            if (existente.isPresent()) {
                return existente.get().id();
            }
        }
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        Lead.Dados dados = new Lead.Dados(capturado.nome(), capturado.empresa(), null, null, capturado.email(),
                capturado.telefone(), canal == Canal.WHATSAPP ? capturado.telefone() : null, canal,
                capturado.campanha(), null, capturado.observacoes());
        Lead salvo = repositorio.salvar(Lead.novo(uuidV7(agora), dados, capturado.idExterno(), null, usuario, agora), true);
        anotar(salvo.id(), TipoDeInteracao.CRIACAO, "Lead capturado automaticamente (" + rotulo(canal)
                + (salvo.campanha() == null ? "" : ", campanha " + salvo.campanha()) + ")", new Pessoa(usuario, null), agora);
        return salvo.id();
    }

    // ---------------------------------------------------------------- linha do tempo

    @Transactional(readOnly = true)
    public List<Interacao> interacoes(UUID leadId) {
        buscar(leadId);
        return repositorio.interacoes(leadId);
    }

    public Interacao registrarInteracao(UUID leadId, TipoDeInteracao tipo, String descricao, Pessoa autor) {
        buscar(leadId);
        Instant agora = clock.instant();
        Interacao i = Interacao.manual(uuidV7(agora), leadId, tipo, descricao, autor, agora);
        repositorio.registrar(i);
        return i;
    }

    // ---------------------------------------------------------------- tarefas

    @Transactional(readOnly = true)
    public List<Tarefa> tarefasDoLead(UUID leadId) {
        buscar(leadId);
        return repositorio.tarefasDoLead(leadId);
    }

    @Transactional(readOnly = true)
    public List<TarefaComLead> tarefasAbertas(String responsavelId) {
        List<Tarefa> tarefas = repositorio.tarefasAbertas(responsavelId == null || responsavelId.isBlank() ? null
                : responsavelId, LIMITE_PADRAO);
        Map<UUID, Lead> leads = new HashMap<>();
        return tarefas.stream().map(t -> {
            Lead l = leads.computeIfAbsent(t.leadId(), this::buscar);
            return new TarefaComLead(t, l.nome(), l.empresa(), l.estagio());
        }).toList();
    }

    /** Tarefa nova. Sem responsável informado, fica com o responsável do lead (ou com quem criou). */
    public Tarefa criarTarefa(UUID leadId, Tarefa.Dados dados, Pessoa autor) {
        Lead lead = buscar(leadId);
        Instant agora = clock.instant();
        Pessoa responsavel = dados.responsavel() != null ? dados.responsavel()
                : lead.responsavel() != null ? lead.responsavel() : autor;
        Tarefa t = Tarefa.nova(uuidV7(agora), leadId,
                new Tarefa.Dados(dados.tipo(), dados.titulo(), dados.venceEm(), responsavel), autor.id(), agora);
        return repositorio.salvarTarefa(t, true);
    }

    public Tarefa atualizarTarefa(UUID id, Tarefa.Dados dados) {
        Tarefa t = buscarTarefa(id);
        t.atualizar(dados);
        return repositorio.salvarTarefa(t, false);
    }

    /** Conclui e leva para a linha do tempo, com a nota de como foi (opcional). */
    public Tarefa concluirTarefa(UUID id, String nota, Pessoa autor) {
        Tarefa t = buscarTarefa(id);
        Instant agora = clock.instant();
        t.concluir(autor.id(), agora);
        Tarefa salva = repositorio.salvarTarefa(t, false);
        repositorio.registrar(Interacao.daTarefa(uuidV7(agora), salva, nota, autor, agora));
        return salva;
    }

    public Tarefa reabrirTarefa(UUID id) {
        Tarefa t = buscarTarefa(id);
        t.reabrir();
        return repositorio.salvarTarefa(t, false);
    }

    public void excluirTarefa(UUID id) {
        buscarTarefa(id);
        repositorio.excluirTarefa(id);
    }

    private Tarefa buscarTarefa(UUID id) {
        return repositorio.buscarTarefa(id).orElseThrow(() -> new TarefaNaoEncontradaException(id));
    }

    // ---------------------------------------------------------------- apoio

    private Lead buscarNaVersao(UUID id, long versaoEsperada) {
        Lead lead = buscar(id);
        if (lead.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Lead", id);
        }
        return lead;
    }

    private void anotar(UUID leadId, TipoDeInteracao tipo, String texto, Pessoa autor, Instant em) {
        repositorio.registrar(new Interacao(uuidV7(em), leadId, tipo, texto, autor, em));
    }

    private static Canal canal(String valor) {
        try {
            return Canal.valueOf(valor == null ? "" : valor.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Canal inválido: " + valor);
        }
    }

    private static String rotulo(Canal canal) {
        return switch (canal) {
            case FACEBOOK -> "Facebook";
            case INSTAGRAM -> "Instagram";
            case LINKEDIN -> "LinkedIn";
            case WHATSAPP -> "WhatsApp";
            case GOOGLE -> "Google";
            case SITE -> "site";
            case INDICACAO -> "indicação";
            case EVENTO -> "evento";
            case PROSPECCAO -> "prospecção ativa";
            case OUTRO -> "outro canal";
        };
    }

    /** UUID v7: ordenável por tempo, bom para índice. */
    private static UUID uuidV7(Instant agora) {
        long msb = (agora.toEpochMilli() << 16) | 0x7000L | (RANDOM.nextInt() & 0x0FFFL);
        long lsb = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(msb, lsb);
    }
}

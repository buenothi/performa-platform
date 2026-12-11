package br.com.performacloud.platform.core.contatos.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.contatos.ContatoAlterado;
import br.com.performacloud.platform.core.contatos.Contatos;
import br.com.performacloud.platform.core.contatos.ResumoDoContato;
import br.com.performacloud.platform.core.contatos.internal.dominio.Contato;
import br.com.performacloud.platform.core.contatos.internal.dominio.Contato.DadosContato;
import br.com.performacloud.platform.core.contatos.internal.dominio.ContatoNaoEncontradoException;
import br.com.performacloud.platform.core.contatos.internal.dominio.ContatoRepositorio;
import br.com.performacloud.platform.core.contatos.internal.dominio.EmpresaInexistenteException;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Casos de uso de contatos. A empresa é validada pela API pública do módulo Clientes ({@link Empresas}). */
@Service
@Transactional
public class ContatoService implements Contatos {

    private final ContatoRepositorio repositorio;
    private final Empresas empresas;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    ContatoService(ContatoRepositorio repositorio, Empresas empresas, ApplicationEventPublisher eventos, Clock clock) {
        this.repositorio = repositorio;
        this.empresas = empresas;
        this.eventos = eventos;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Contato> listar(UUID empresaId) {
        exigirEmpresa(empresaId);
        return repositorio.listarAtivos(empresaId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResumoDoContato> daEmpresa(UUID empresaId) {
        return repositorio.listarAtivos(empresaId).stream()
                .map(c -> new ResumoDoContato(c.id(), c.nome(), c.cpf(), c.email(), c.cargo(),
                        new LinkedHashSet<>(c.nomesDosPapeis())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Set<String>> papeisPorEmpresa() {
        return repositorio.papeisPorEmpresa();
    }

    @Transactional(readOnly = true)
    public Contato buscar(UUID empresaId, UUID contatoId) {
        return repositorio.buscarAtivo(empresaId, contatoId)
                .orElseThrow(() -> new ContatoNaoEncontradoException(contatoId));
    }

    public Contato criar(UUID empresaId, DadosContato dados) {
        exigirEmpresa(empresaId);
        TenantContext ctx = TenantContext.exigir();
        Instant agora = clock.instant();
        Contato contato = repositorio.salvar(Contato.novo(UUID.randomUUID(), empresaId, dados, ctx.usuarioId(), agora));
        publicar(contato, ContatoAlterado.Tipo.CRIADO, ctx, agora);
        return contato;
    }

    public Contato atualizar(UUID empresaId, UUID contatoId, long versaoEsperada, DadosContato dados) {
        Contato contato = buscar(empresaId, contatoId);
        if (contato.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Contato", contatoId);
        }
        TenantContext ctx = TenantContext.exigir();
        Instant agora = clock.instant();
        contato.atualizar(dados, ctx.usuarioId(), agora);
        Contato salvo = repositorio.salvar(contato);
        publicar(salvo, ContatoAlterado.Tipo.ATUALIZADO, ctx, agora);
        return salvo;
    }

    public void remover(UUID empresaId, UUID contatoId) {
        Contato contato = buscar(empresaId, contatoId);
        TenantContext ctx = TenantContext.exigir();
        Instant agora = clock.instant();
        contato.anonimizar(ctx.usuarioId(), agora);
        Contato salvo = repositorio.salvar(contato);
        publicar(salvo, ContatoAlterado.Tipo.REMOVIDO, ctx, agora);
    }

    private void exigirEmpresa(UUID empresaId) {
        if (!empresas.existe(empresaId)) {
            throw new EmpresaInexistenteException(empresaId);
        }
    }

    private void publicar(Contato c, ContatoAlterado.Tipo tipo, TenantContext ctx, Instant agora) {
        eventos.publishEvent(new ContatoAlterado(UUID.randomUUID(), c.empresaId(), c.id(), tipo,
                c.nomesDosPapeis(), ctx.usuarioId(), ctx.tipo(), agora));
    }
}

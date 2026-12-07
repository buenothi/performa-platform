package br.com.performacloud.platform.core.contatos.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.contatos.ContatoAlterado;
import br.com.performacloud.platform.core.contatos.internal.Contato.DadosContato;
import br.com.performacloud.platform.core.shared.TenantContext;

@Service
@Transactional
class ContatoService {

    private final ContatoRepository repository;
    private final Empresas empresas;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    ContatoService(ContatoRepository repository, Empresas empresas, ApplicationEventPublisher eventos, Clock clock) {
        this.repository = repository;
        this.empresas = empresas;
        this.eventos = eventos;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    List<Contato> listar(UUID empresaId) {
        exigirEmpresa(empresaId);
        return repository.findByEmpresaIdAndExcluidoEmIsNullOrderByNome(empresaId);
    }

    @Transactional(readOnly = true)
    Contato buscar(UUID empresaId, UUID contatoId) {
        return repository.findByIdAndEmpresaIdAndExcluidoEmIsNull(contatoId, empresaId)
                .orElseThrow(() -> new ContatoNaoEncontradoException(contatoId));
    }

    Contato criar(UUID empresaId, DadosContato dados) {
        exigirEmpresa(empresaId);
        TenantContext ctx = TenantContext.exigir();
        Instant agora = clock.instant();
        Contato contato = Contato.novo(UUID.randomUUID(), empresaId, dados, ctx.usuarioId(), agora);
        repository.saveAndFlush(contato);
        publicar(contato, ContatoAlterado.Tipo.CRIADO, ctx, agora);
        return contato;
    }

    Contato atualizar(UUID empresaId, UUID contatoId, long versaoEsperada, DadosContato dados) {
        Contato contato = buscar(empresaId, contatoId);
        if (contato.getVersao() != versaoEsperada) {
            throw new ObjectOptimisticLockingFailureException(Contato.class, contatoId);
        }
        TenantContext ctx = TenantContext.exigir();
        Instant agora = clock.instant();
        contato.atualizar(dados, ctx.usuarioId(), agora);
        repository.flush();
        publicar(contato, ContatoAlterado.Tipo.ATUALIZADO, ctx, agora);
        return contato;
    }

    void remover(UUID empresaId, UUID contatoId) {
        Contato contato = buscar(empresaId, contatoId);
        TenantContext ctx = TenantContext.exigir();
        Instant agora = clock.instant();
        contato.anonimizar(ctx.usuarioId(), agora);
        publicar(contato, ContatoAlterado.Tipo.REMOVIDO, ctx, agora);
    }

    private void exigirEmpresa(UUID empresaId) {
        if (!empresas.existe(empresaId)) {
            throw new EmpresaInexistenteException(empresaId);
        }
    }

    private void publicar(Contato c, ContatoAlterado.Tipo tipo, TenantContext ctx, Instant agora) {
        eventos.publishEvent(new ContatoAlterado(UUID.randomUUID(), c.getEmpresaId(), c.getId(), tipo,
                c.nomesDosPapeis(), ctx.usuarioId(), ctx.tipo(), agora));
    }

    static class ContatoNaoEncontradoException extends RuntimeException {
        ContatoNaoEncontradoException(UUID id) {
            super("Contato " + id + " não encontrado");
        }
    }

    static class EmpresaInexistenteException extends RuntimeException {
        EmpresaInexistenteException(UUID id) {
            super("Empresa " + id + " não encontrada");
        }
    }
}

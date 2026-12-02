package br.com.performacloud.platform.core.clientes.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.EmpresaCriada;
import br.com.performacloud.platform.core.shared.TenantContext;

@Service
@Transactional
class EmpresaService {

    private static final int LIMITE_PADRAO = 50;

    private final EmpresaRepository repository;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    EmpresaService(EmpresaRepository repository, ApplicationEventPublisher eventos, Clock clock) {
        this.repository = repository;
        this.eventos = eventos;
        this.clock = clock;
    }

    Empresa criar(NovaEmpresa cmd) {
        Documento documento = new Documento(cmd.documento());
        if (repository.existsByDocumento(documento.numero())) {
            throw new DocumentoDuplicadoException();
        }
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        Empresa empresa = Empresa.nova(uuidV7(agora), documento, cmd.razaoSocial(), cmd.nomeFantasia(),
                cmd.segmento(), cmd.qtdUsuarios(), usuario, agora);
        repository.save(empresa);
        eventos.publishEvent(new EmpresaCriada(UUID.randomUUID(), empresa.getId(), usuario, agora));
        return empresa;
    }

    @Transactional(readOnly = true)
    List<Empresa> listar(Estagio estagio, Integer limite) {
        PageRequest pagina = PageRequest.of(0, limite == null ? LIMITE_PADRAO : Math.min(limite, 200));
        return estagio == null
                ? repository.findAllByOrderByRazaoSocial(pagina)
                : repository.findByEstagioOrderByRazaoSocial(estagio, pagina);
    }

    @Transactional(readOnly = true)
    Empresa buscar(UUID id) {
        return repository.findById(id).orElseThrow(() -> new EmpresaNaoEncontradaException(id));
    }

    Empresa atualizar(UUID id, long versaoEsperada, AtualizacaoEmpresa cmd) {
        Empresa empresa = buscar(id);
        if (empresa.getVersao() != versaoEsperada) {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(Empresa.class, id);
        }
        empresa.atualizar(cmd.razaoSocial(), cmd.nomeFantasia(), cmd.segmento(), cmd.qtdUsuarios(),
                TenantContext.exigir().usuarioId(), clock.instant());
        return empresa;
    }

    /** UUID v7: ordenável por tempo, bom para índice. */
    static UUID uuidV7(Instant agora) {
        long millis = agora.toEpochMilli();
        java.security.SecureRandom random = new java.security.SecureRandom();
        long msb = (millis << 16) | 0x7000L | (random.nextInt() & 0x0FFFL);
        long lsb = (random.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(msb, lsb);
    }

    record NovaEmpresa(String documento, String razaoSocial, String nomeFantasia, Segmento segmento, Integer qtdUsuarios) {
    }

    record AtualizacaoEmpresa(String razaoSocial, String nomeFantasia, Segmento segmento, Integer qtdUsuarios) {
    }
}

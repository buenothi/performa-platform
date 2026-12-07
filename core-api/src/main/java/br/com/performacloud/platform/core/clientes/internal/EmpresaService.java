package br.com.performacloud.platform.core.clientes.internal;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.EmpresaAtualizada;
import br.com.performacloud.platform.core.clientes.EmpresaCriada;
import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.clientes.EstagioDaEmpresaAlterado;
import br.com.performacloud.platform.core.clientes.internal.Empresa.DadosCadastrais;
import br.com.performacloud.platform.core.shared.TenantContext;

@Service
@Transactional
class EmpresaService implements Empresas {

    private static final int LIMITE_PADRAO = 50;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmpresaRepository repository;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    EmpresaService(EmpresaRepository repository, ApplicationEventPublisher eventos, Clock clock) {
        this.repository = repository;
        this.eventos = eventos;
        this.clock = clock;
    }

    Empresa criar(String documentoInformado, DadosCadastrais dados) {
        Documento documento = new Documento(documentoInformado);
        if (repository.existsByDocumento(documento.numero())) {
            throw new DocumentoDuplicadoException();
        }
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        Empresa empresa = Empresa.nova(uuidV7(agora), documento, dados, usuario, agora);
        repository.save(empresa);
        eventos.publishEvent(new EmpresaCriada(UUID.randomUUID(), empresa.getId(), usuario, agora));
        return empresa;
    }

    @Transactional(readOnly = true)
    List<Empresa> listar(Estagio estagio, String busca, Integer limite) {
        PageRequest pagina = PageRequest.of(0, limite == null ? LIMITE_PADRAO : Math.min(limite, 200));
        String termo = busca == null || busca.isBlank() ? null : busca.trim().toLowerCase(java.util.Locale.ROOT);
        if (termo == null) {
            return estagio == null
                    ? repository.findAllByOrderByRazaoSocial(pagina)
                    : repository.findByEstagioOrderByRazaoSocial(estagio, pagina);
        }
        String digitos = termo.replaceAll("\\D", "");
        return repository.buscar(estagio, "%" + termo + "%", digitos.isEmpty() ? null : digitos + "%", pagina);
    }

    @Transactional(readOnly = true)
    Empresa buscar(UUID id) {
        return repository.findById(id).orElseThrow(() -> new EmpresaNaoEncontradaException(id));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existe(UUID empresaId) {
        return repository.existsById(empresaId);
    }

    /**
     * Atualiza o cadastro. O cliente (Smart Cloud) não mexe na origem, que é informação interna da Performa.
     */
    Empresa atualizar(UUID id, long versaoEsperada, DadosCadastrais dados) {
        Empresa empresa = buscarNaVersao(id, versaoEsperada);
        TenantContext contexto = TenantContext.exigir();
        DadosCadastrais efetivos = contexto.operador() ? dados : new DadosCadastrais(dados.razaoSocial(),
                dados.nomeFantasia(), dados.inscricaoEstadual(), dados.inscricaoMunicipal(), dados.segmento(),
                dados.porte(), dados.qtdUsuarios(), empresa.getOrigem(), dados.enderecos());
        Instant agora = clock.instant();
        List<String> campos = empresa.atualizar(efetivos, contexto.usuarioId(), agora);
        if (!campos.isEmpty()) {
            eventos.publishEvent(new EmpresaAtualizada(UUID.randomUUID(), empresa.getId(), contexto.usuarioId(),
                    contexto.tipo(), campos, agora));
        }
        // Flush para o ETag da resposta já sair com a versão nova.
        repository.flush();
        return empresa;
    }

    Empresa mudarEstagio(UUID id, long versaoEsperada, Estagio novo) {
        if (novo == null) {
            throw new IllegalArgumentException("Informe o estágio");
        }
        Empresa empresa = buscarNaVersao(id, versaoEsperada);
        Estagio anterior = empresa.getEstagio();
        if (anterior == novo) {
            return empresa;
        }
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        empresa.moverPara(novo, usuario, agora);
        eventos.publishEvent(new EstagioDaEmpresaAlterado(UUID.randomUUID(), empresa.getId(), usuario,
                anterior.name(), novo.name(), agora));
        repository.flush();
        return empresa;
    }

    private Empresa buscarNaVersao(UUID id, long versaoEsperada) {
        Empresa empresa = buscar(id);
        if (empresa.getVersao() != versaoEsperada) {
            throw new ObjectOptimisticLockingFailureException(Empresa.class, id);
        }
        return empresa;
    }

    /** UUID v7: ordenável por tempo, bom para índice. */
    static UUID uuidV7(Instant agora) {
        long millis = agora.toEpochMilli();
        long msb = (millis << 16) | 0x7000L | (RANDOM.nextInt() & 0x0FFFL);
        long lsb = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(msb, lsb);
    }
}

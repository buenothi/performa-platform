package br.com.performacloud.platform.core.clientes.internal.aplicacao;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.EmpresaAtualizada;
import br.com.performacloud.platform.core.clientes.EmpresaCriada;
import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.clientes.EstagioDaEmpresaAlterado;
import br.com.performacloud.platform.core.clientes.internal.dominio.DadosCadastrais;
import br.com.performacloud.platform.core.clientes.internal.dominio.Documento;
import br.com.performacloud.platform.core.clientes.internal.dominio.DocumentoDuplicadoException;
import br.com.performacloud.platform.core.clientes.internal.dominio.Empresa;
import br.com.performacloud.platform.core.clientes.internal.dominio.EmpresaNaoEncontradaException;
import br.com.performacloud.platform.core.clientes.internal.dominio.EmpresaRepositorio;
import br.com.performacloud.platform.core.clientes.internal.dominio.Estagio;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/**
 * Casos de uso do cadastro de empresas. Orquestra o domínio, a porta de persistência e os eventos; não conhece
 * HTTP nem JPA. Usa o Spring só para transação e publicação de eventos (que o outbox do Modulith exige).
 */
@Service
@Transactional
public class EmpresaService implements Empresas {

    private static final int LIMITE_PADRAO = 50;
    private static final int LIMITE_MAXIMO = 200;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmpresaRepositorio repositorio;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    EmpresaService(EmpresaRepositorio repositorio, ApplicationEventPublisher eventos, Clock clock) {
        this.repositorio = repositorio;
        this.eventos = eventos;
        this.clock = clock;
    }

    public Empresa criar(String documentoInformado, DadosCadastrais dados) {
        Documento documento = new Documento(documentoInformado);
        if (repositorio.existeDocumento(documento.numero())) {
            throw new DocumentoDuplicadoException();
        }
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        Empresa empresa = repositorio.salvar(Empresa.nova(uuidV7(agora), documento, dados, usuario, agora));
        eventos.publishEvent(new EmpresaCriada(UUID.randomUUID(), empresa.id(), usuario, agora));
        return empresa;
    }

    @Transactional(readOnly = true)
    public List<Empresa> listar(Estagio estagio, String busca, Integer limite) {
        int quantos = limite == null ? LIMITE_PADRAO : Math.min(limite, LIMITE_MAXIMO);
        String termo = busca == null || busca.isBlank() ? null : busca.trim().toLowerCase(Locale.ROOT);
        String digitos = termo == null ? "" : termo.replaceAll("\\D", "");
        return repositorio.listar(estagio, termo, digitos.isEmpty() ? null : digitos, quantos);
    }

    @Transactional(readOnly = true)
    public Empresa buscar(UUID id) {
        return repositorio.buscar(id).orElseThrow(() -> new EmpresaNaoEncontradaException(id));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existe(UUID empresaId) {
        return repositorio.existe(empresaId);
    }

    /** Atualiza o cadastro. O cliente (Smart Cloud) não mexe na origem, que é informação interna da Performa. */
    public Empresa atualizar(UUID id, long versaoEsperada, DadosCadastrais dados) {
        Empresa empresa = buscarNaVersao(id, versaoEsperada);
        TenantContext contexto = TenantContext.exigir();
        DadosCadastrais efetivos = contexto.operador() ? dados : dados.comOrigem(empresa.origem());
        Instant agora = clock.instant();
        List<String> campos = empresa.atualizar(efetivos, contexto.usuarioId(), agora);
        Empresa salva = repositorio.salvar(empresa);
        if (!campos.isEmpty()) {
            eventos.publishEvent(new EmpresaAtualizada(UUID.randomUUID(), salva.id(), contexto.usuarioId(),
                    contexto.tipo(), campos, agora));
        }
        return salva;
    }

    public Empresa mudarEstagio(UUID id, long versaoEsperada, Estagio novo) {
        if (novo == null) {
            throw new IllegalArgumentException("Informe o estágio");
        }
        Empresa empresa = buscarNaVersao(id, versaoEsperada);
        Estagio anterior = empresa.estagio();
        if (anterior == novo) {
            return empresa;
        }
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        empresa.moverPara(novo, usuario, agora);
        Empresa salva = repositorio.salvar(empresa);
        eventos.publishEvent(new EstagioDaEmpresaAlterado(UUID.randomUUID(), salva.id(), usuario,
                anterior.name(), novo.name(), agora));
        return salva;
    }

    private Empresa buscarNaVersao(UUID id, long versaoEsperada) {
        Empresa empresa = buscar(id);
        if (empresa.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Empresa", id);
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

package br.com.performacloud.platform.core.clientes.internal.aplicacao;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Locale;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.EmpresaAtualizada;
import br.com.performacloud.platform.core.clientes.EmpresaCriada;
import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.clientes.EstagioDaEmpresaAlterado;
import br.com.performacloud.platform.core.clientes.FichaDaEmpresa;
import br.com.performacloud.platform.core.clientes.ResponsavelDaEmpresaAlterado;
import br.com.performacloud.platform.core.clientes.SituacaoDaEmpresa;
import br.com.performacloud.platform.core.clientes.internal.dominio.DadosCadastrais;
import br.com.performacloud.platform.core.clientes.internal.dominio.Documento;
import br.com.performacloud.platform.core.clientes.internal.dominio.DocumentoDuplicadoException;
import br.com.performacloud.platform.core.clientes.internal.dominio.Empresa;
import br.com.performacloud.platform.core.clientes.internal.dominio.EmpresaNaoEncontradaException;
import br.com.performacloud.platform.core.clientes.internal.dominio.EmpresaRepositorio;
import br.com.performacloud.platform.core.clientes.internal.dominio.Estagio;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoEndereco;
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
        Empresa nova = Empresa.nova(uuidV7(agora), documento, dados, usuario, agora);
        // Quem cadastra passa a cuidar da empresa; dá para trocar depois na ficha.
        if (TenantContext.exigir().operador()) {
            nova.definirResponsavel(usuario);
        }
        Empresa empresa = repositorio.salvar(nova);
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

    @Override
    @Transactional(readOnly = true)
    public Optional<FichaDaEmpresa> ficha(UUID empresaId) {
        return repositorio.buscar(empresaId).map(EmpresaService::ficha);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> razoesSociais(Collection<UUID> empresaIds) {
        return repositorio.razoesSociais(empresaIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SituacaoDaEmpresa> situacoes(int limite) {
        return repositorio.listar(null, null, null, limite).stream()
                .map(e -> new SituacaoDaEmpresa(e.id(), e.razaoSocial(), e.nomeFantasia(), e.estagio().name(),
                        e.qtdUsuarios(),
                        e.enderecos().stream().anyMatch(end -> end.tipo() == TipoEndereco.SEDE && end.codigoIbge() != null),
                        e.responsavelId(), e.criadoEm(), e.atualizadoEm()))
                .toList();
    }

    /** Chamado pelo módulo Contratos quando um contrato entra em vigor. Não exige versão: é efeito de sistema. */
    @Override
    public void marcarComoAtiva(UUID empresaId) {
        Empresa empresa = buscar(empresaId);
        Estagio anterior = empresa.estagio();
        if (anterior == Estagio.ATIVO) {
            return;
        }
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        empresa.moverPara(Estagio.ATIVO, usuario, agora);
        Empresa salva = repositorio.salvar(empresa);
        eventos.publishEvent(new EstagioDaEmpresaAlterado(UUID.randomUUID(), salva.id(), usuario,
                anterior.name(), Estagio.ATIVO.name(), null, agora));
    }

    private static FichaDaEmpresa ficha(Empresa e) {
        FichaDaEmpresa.Endereco sede = e.enderecos().stream()
                .filter(end -> end.tipo() == TipoEndereco.SEDE)
                .findFirst()
                .map(end -> new FichaDaEmpresa.Endereco(end.cep(), end.logradouro(), end.numero(), end.complemento(),
                        end.bairro(), end.municipio(), end.uf()))
                .orElse(null);
        return new FichaDaEmpresa(e.id(), e.tipoPessoa().name(), e.documento(), e.razaoSocial(), e.nomeFantasia(),
                e.inscricaoEstadual(), e.inscricaoMunicipal(), e.estagio().name(), sede);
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
        return mudarEstagio(id, versaoEsperada, novo, null);
    }

    public Empresa mudarEstagio(UUID id, long versaoEsperada, Estagio novo, String motivo) {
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
                anterior.name(), novo.name(), motivo == null || motivo.isBlank() ? null : motivo.strip(), agora));
        return salva;
    }

    /** Troca a pessoa do time que cuida da empresa. Só o time Performa. */
    public Empresa definirResponsavel(UUID id, long versaoEsperada, String responsavelId) {
        TenantContext contexto = TenantContext.exigir();
        if (!contexto.operador()) {
            throw new AccessDeniedException("Só o time Performa define o responsável");
        }
        Empresa empresa = buscarNaVersao(id, versaoEsperada);
        String anterior = empresa.responsavelId();
        if (!empresa.definirResponsavel(responsavelId)) {
            return empresa;
        }
        Empresa salva = repositorio.salvar(empresa);
        eventos.publishEvent(new ResponsavelDaEmpresaAlterado(UUID.randomUUID(), salva.id(), contexto.usuarioId(),
                anterior, salva.responsavelId(), clock.instant()));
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

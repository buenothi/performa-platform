package br.com.performacloud.platform.core.contratos.internal.aplicacao;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.arquivos.Arquivos;
import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.clientes.FichaDaEmpresa;
import br.com.performacloud.platform.core.configuracoes.ConfiguracoesDaPerforma;
import br.com.performacloud.platform.core.configuracoes.DadosDaPerforma;
import br.com.performacloud.platform.core.contatos.Contatos;
import br.com.performacloud.platform.core.contatos.ResumoDoContato;
import br.com.performacloud.platform.core.contratos.ContratoAtivado;
import br.com.performacloud.platform.core.contratos.Contratos;
import br.com.performacloud.platform.core.contratos.ResumoDoContrato;
import br.com.performacloud.platform.core.contratos.StatusDoContratoAlterado;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato.Ator;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato.DadosDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.ContratoNaoEncontradoException;
import br.com.performacloud.platform.core.contratos.internal.dominio.ContratoRepositorio;
import br.com.performacloud.platform.core.contratos.internal.dominio.DocumentoDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.EmpresaNaoEncontradaException;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloRepositorio;
import br.com.performacloud.platform.core.contratos.internal.dominio.MudancaDeStatus;
import br.com.performacloud.platform.core.contratos.internal.dominio.PendenciasException;
import br.com.performacloud.platform.core.contratos.internal.dominio.StatusContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.TransicaoInvalidaException;
import br.com.performacloud.platform.core.contratos.internal.dominio.VersaoDoModelo;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloNaoEncontradoException;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/**
 * Casos de uso do contrato: montar o rascunho, gerar o documento, enviar, aceitar, ativar e cancelar. Fala com
 * Clientes e Contatos só pelas APIs públicas deles.
 */
@Service
@Transactional
public class ContratoService implements Contratos {

    /** Datas de contrato são datas brasileiras. */
    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final String SIGNATARIO = "SIGNATARIO";
    private static final String FOCAL = "FOCAL";
    private static final int LIMITE_DA_LISTA = 200;

    private final ContratoRepositorio contratos;
    private final ModeloRepositorio modelos;
    private final Empresas empresas;
    private final Contatos contatos;
    private final MotorDeModelos motor;
    private final GeradorDePdf pdf;
    private final Arquivos arquivos;
    private final ProvedorAssinatura assinatura;
    private final ConfiguracoesDaPerforma configuracoes;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    ContratoService(ContratoRepositorio contratos, ModeloRepositorio modelos, Empresas empresas, Contatos contatos,
                    MotorDeModelos motor, GeradorDePdf pdf, Arquivos arquivos,
                    ProvedorAssinatura assinatura, ConfiguracoesDaPerforma configuracoes, ApplicationEventPublisher eventos,
                    Clock clock) {
        this.contratos = contratos;
        this.modelos = modelos;
        this.empresas = empresas;
        this.contatos = contatos;
        this.motor = motor;
        this.pdf = pdf;
        this.arquivos = arquivos;
        this.assinatura = assinatura;
        this.configuracoes = configuracoes;
        this.eventos = eventos;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Contrato> listar(UUID empresaId, StatusContrato status) {
        return contratos.listar(empresaId, status, LIMITE_DA_LISTA);
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> razoesSociais(Collection<UUID> empresaIds) {
        return empresas.razoesSociais(empresaIds);
    }

    @Transactional(readOnly = true)
    public Contrato buscar(UUID empresaId, UUID contratoId) {
        return contratos.buscar(empresaId, contratoId)
                .orElseThrow(() -> new ContratoNaoEncontradoException(contratoId));
    }

    /** Visão do cliente: rascunhos não existem para ele. */
    @Transactional(readOnly = true)
    public List<Contrato> listarDoCliente(UUID empresaId) {
        return contratos.listar(empresaId, null, LIMITE_DA_LISTA).stream().filter(Contrato::visivelAoCliente).toList();
    }

    @Transactional(readOnly = true)
    public Contrato buscarDoCliente(UUID empresaId, UUID contratoId) {
        Contrato c = buscar(empresaId, contratoId);
        if (!c.visivelAoCliente()) {
            throw new ContratoNaoEncontradoException(contratoId);
        }
        return c;
    }

    /** Novo rascunho a partir da última versão publicada do modelo. */
    public Contrato criar(UUID empresaId, UUID modeloId, DadosDoContrato dados) {
        if (!empresas.existe(empresaId)) {
            throw new EmpresaNaoEncontradaException(empresaId);
        }
        VersaoDoModelo versao = ultimaVersaoPublicada(modeloId);
        Instant agora = clock.instant();
        String numero = contratos.proximoNumero(agora.atZone(FUSO).getYear());
        Contrato c = Contrato.novo(UUID.randomUUID(), empresaId, numero, versao.id(), dados, ator(), agora);
        Contrato salvo = contratos.salvar(c);
        publicarStatus(salvo, null, agora);
        return salvo;
    }

    /**
     * Edita o rascunho.
     *
     * @param modeloId {@code null} mantém a versão do modelo; informado, troca para a última versão publicada dele
     */
    public Contrato editar(UUID empresaId, UUID contratoId, long versaoEsperada, UUID modeloId,
                           DadosDoContrato dados) {
        Contrato c = naVersao(empresaId, contratoId, versaoEsperada);
        UUID versaoDoModelo = modeloId == null ? c.modeloVersaoId() : ultimaVersaoPublicada(modeloId).id();
        c.editar(versaoDoModelo, dados, ator(), clock.instant());
        return contratos.salvar(c);
    }

    /** O documento como sairia agora, com o que falta para enviar. No time Performa, não grava nada. */
    @Transactional(readOnly = true)
    public Previa preVisualizar(UUID empresaId, UUID contratoId) {
        Contrato c = buscar(empresaId, contratoId);
        Montagem m = montar(c);
        return new Previa(motor.renderizar(c.numero(), m.versao().corpo(), m.variaveis()), m.pendencias());
    }

    /** Gera o PDF, congela com hash e libera para o cliente aceitar. */
    public Contrato enviarParaAssinatura(UUID empresaId, UUID contratoId, long versaoEsperada) {
        Contrato c = naVersao(empresaId, contratoId, versaoEsperada);
        Montagem m = montar(c);
        if (!m.pendencias().isEmpty()) {
            throw new PendenciasException(m.pendencias());
        }
        Instant agora = clock.instant();
        Ator ator = ator();
        byte[] conteudo = pdf.gerar(motor.renderizar(c.numero(), m.versao().corpo(), m.variaveis()));
        UUID documentoId = UUID.randomUUID();
        String chave = "contratos/" + empresaId + "/" + contratoId + "/" + documentoId + ".pdf";
        arquivos.guardar(empresaId, chave, caminhoLegivel(c, documentoId), "application/pdf", conteudo);
        String hash = sha256(conteudo);
        assinatura.enviar(contratoId, chave, hash);
        StatusContrato antes = c.status();
        c.enviarParaAssinatura(new DocumentoDoContrato(documentoId, m.versao().id(), m.variaveis(), hash, chave,
                conteudo.length, agora, ator.id(), assinatura.nome(), null), ator, agora);
        Contrato salvo = contratos.salvar(c);
        publicarStatus(salvo, antes, agora);
        return salvo;
    }

    public Contrato reabrir(UUID empresaId, UUID contratoId, long versaoEsperada, String motivo) {
        return transicao(empresaId, contratoId, versaoEsperada, (c, ator, agora) -> c.reabrir(motivo, ator, agora));
    }

    public Contrato cancelar(UUID empresaId, UUID contratoId, long versaoEsperada, String motivo) {
        return transicao(empresaId, contratoId, versaoEsperada, (c, ator, agora) -> c.cancelar(motivo, ator, agora));
    }

    /** Ativação manual (por exemplo, vigência retroativa combinada com o cliente). */
    public Contrato ativar(UUID empresaId, UUID contratoId, long versaoEsperada) {
        Contrato c = naVersao(empresaId, contratoId, versaoEsperada);
        return ativarAgora(c, ator(), clock.instant());
    }

    /**
     * Aceite simples pelo cliente. Se a vigência já começou, o contrato entra em vigor na hora.
     *
     * @param hashConfirmado hash do documento que o cliente tinha aberto
     */
    public Contrato aceitar(UUID empresaId, UUID contratoId, String hashConfirmado, String ip, String userAgent) {
        Contrato c = buscarDoCliente(empresaId, contratoId);
        if (hashConfirmado == null || hashConfirmado.isBlank()) {
            throw new IllegalArgumentException("Confirme o documento que você está aceitando");
        }
        Ator ator = ator();
        Instant agora = clock.instant();
        StatusContrato antes = c.status();
        c.registrarAceite(new DocumentoDoContrato.Aceite(ator.id(), agora, limitar(ip, 64), limitar(userAgent, 400),
                hashConfirmado.trim()), ator, agora);
        Contrato salvo = contratos.salvar(c);
        publicarStatus(salvo, antes, agora);
        if (salvo.prontoParaAtivar(hoje())) {
            return ativarAgora(salvo, ator, agora);
        }
        return salvo;
    }

    /** O cliente não concorda com o documento: o contrato é cancelado com o motivo dele. */
    public Contrato recusar(UUID empresaId, UUID contratoId, String motivo) {
        Contrato c = buscarDoCliente(empresaId, contratoId);
        Instant agora = clock.instant();
        StatusContrato antes = c.status();
        if (antes != StatusContrato.AGUARDANDO_ASSINATURA) {
            throw new TransicaoInvalidaException("Este contrato não está aguardando assinatura");
        }
        // Recusar não encerra a negociação: o contrato volta a rascunho para o time ajustar e reenviar.
        c.reabrir(motivo == null || motivo.isBlank() ? null : "Cliente pediu ajustes: " + motivo.trim(), ator(), agora);
        Contrato salvo = contratos.salvar(c);
        publicarStatus(salvo, antes, agora);
        return salvo;
    }

    /** Pasta por empresa no Drive/Dropbox: Contratos/Empresa X/CT-2026-0001 - 1a2b3c4d.pdf */
    private String caminhoLegivel(Contrato c, UUID documentoId) {
        String empresa = empresas.razoesSociais(Set.of(c.empresaId())).getOrDefault(c.empresaId(), c.empresaId().toString());
        return "Contratos/" + empresa.replace('/', '-') + "/" + c.numero() + " - " + documentoId.toString().substring(0, 8)
                + ".pdf";
    }

    @Transactional(readOnly = true)
    public byte[] pdf(Contrato c) {
        if (c.documento() == null) {
            throw new ContratoNaoEncontradoException(c.id());
        }
        return arquivos.ler(c.documento().chaveDoArquivo())
                .orElseThrow(() -> new IllegalStateException("PDF do contrato " + c.numero() + " sumiu do armazenamento"));
    }

    /** Job diário: assinados cuja vigência começou entram em vigor. Roda como sistema, no tenant da Performa. */
    public int ativarOsQueComecaramHoje() {
        LocalDate hoje = hoje();
        Instant agora = clock.instant();
        int ativados = 0;
        for (Contrato c : contratos.assinadosComVigenciaAte(hoje)) {
            ativarAgora(c, Ator.SISTEMA, agora);
            ativados++;
        }
        return ativados;
    }

    private Contrato ativarAgora(Contrato c, Ator ator, Instant agora) {
        StatusContrato antes = c.status();
        c.ativar(ator, agora);
        Contrato salvo = contratos.salvar(c);
        publicarStatus(salvo, antes, agora, ator);
        empresas.marcarComoAtiva(salvo.empresaId());
        eventos.publishEvent(new ContratoAtivado(UUID.randomUUID(), salvo.id(), salvo.empresaId(), salvo.numero(),
                salvo.condicoes().vigenciaInicio(), salvo.condicoes().vigenciaMeses(), salvo.valorMensalTotal(),
                salvo.valorImplantacaoTotal(),
                salvo.itens().stream().map(i -> new ContratoAtivado.Item(i.descricao(), i.quantidade(),
                        i.valorUnitario(), i.valorImplantacao())).toList(),
                ator.id(), agora));
        return salvo;
    }

    private Contrato transicao(UUID empresaId, UUID contratoId, long versaoEsperada, Transicao t) {
        Contrato c = naVersao(empresaId, contratoId, versaoEsperada);
        Instant agora = clock.instant();
        StatusContrato antes = c.status();
        t.aplicar(c, ator(), agora);
        Contrato salvo = contratos.salvar(c);
        publicarStatus(salvo, antes, agora);
        return salvo;
    }

    private Montagem montar(Contrato c) {
        VersaoDoModelo versao = modelos.buscarVersao(c.modeloVersaoId())
                .orElseThrow(() -> new ModeloNaoEncontradoException(c.modeloVersaoId()));
        FichaDaEmpresa empresa = empresas.ficha(c.empresaId())
                .orElseThrow(() -> new EmpresaNaoEncontradaException(c.empresaId()));
        List<ResumoDoContato> pessoas = contatos.daEmpresa(c.empresaId());
        List<String> pendencias = new ArrayList<>(c.pendencias(versao));
        ResumoDoContato signatario = null;
        if (c.signatarioId() != null) {
            signatario = pessoas.stream().filter(p -> p.id().equals(c.signatarioId()) && p.tem(SIGNATARIO))
                    .findFirst().orElse(null);
            if (signatario == null) {
                pendencias.add("O signatário escolhido não é mais um contato com papel Signatário");
            }
        } else {
            signatario = pessoas.stream().filter(p -> p.tem(SIGNATARIO)).findFirst().orElse(null);
            if (signatario == null) {
                pendencias.add("Cadastre um contato com papel Signatário");
            }
        }
        if (pessoas.stream().noneMatch(p -> p.tem(FOCAL))) {
            pendencias.add("Cadastre um contato com papel Ponto focal");
        }
        Map<String, Object> variaveis = MontagemDasVariaveis.montar(c, empresa, signatario, contratada(), hoje());
        for (String p : MontagemDasVariaveis.faltando(versao.referencias(), variaveis)) {
            if (!pendencias.contains(p)) {
                pendencias.add(p);
            }
        }
        return new Montagem(versao, variaveis, List.copyOf(pendencias));
    }

    private VersaoDoModelo ultimaVersaoPublicada(UUID modeloId) {
        if (modeloId == null) {
            throw new IllegalArgumentException("Escolha o modelo do contrato");
        }
        return modelos.buscar(modeloId)
                .orElseThrow(() -> new ModeloNaoEncontradoException(modeloId))
                .ultimaPublicada()
                .orElseThrow(() -> new IllegalArgumentException("Este modelo ainda não tem versão publicada"));
    }

    private Contrato naVersao(UUID empresaId, UUID contratoId, long versaoEsperada) {
        Contrato c = buscar(empresaId, contratoId);
        if (c.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Contrato", contratoId);
        }
        return c;
    }

    private void publicarStatus(Contrato c, StatusContrato de, Instant agora) {
        publicarStatus(c, de, agora, ator());
    }

    private void publicarStatus(Contrato c, StatusContrato de, Instant agora, Ator ator) {
        TipoTenant tipo = "SISTEMA".equals(ator.tipo()) ? TipoTenant.OPERADOR : TipoTenant.valueOf(ator.tipo());
        eventos.publishEvent(new StatusDoContratoAlterado(UUID.randomUUID(), c.empresaId(), c.id(), c.numero(),
                de == null ? null : de.name(), c.status().name(), ator.id(), tipo, agora));
    }

    private LocalDate hoje() {
        return LocalDate.now(clock.withZone(FUSO));
    }

    private static Ator ator() {
        TenantContext ctx = TenantContext.exigir();
        return new Ator(ctx.usuarioId(), ctx.tipo().name());
    }

    static String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String limitar(String s, int max) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    private record Montagem(VersaoDoModelo versao, Map<String, Object> variaveis, List<String> pendencias) {
    }

    @FunctionalInterface
    private interface Transicao {
        void aplicar(Contrato c, Ator ator, Instant agora);
    }

    /** A Performa como contratada, sempre com os dados atuais de Configurações. */
    private Contratada contratada() {
        DadosDaPerforma d = configuracoes.dadosDaPerforma();
        return new Contratada(d.razaoSocial(), d.cnpj(), d.endereco());
    }

    /** Para o painel do time. Até 1000 contratos por status bastam enquanto a base é pequena. */
    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Set<String>> emAndamentoPorEmpresa() {
        Map<UUID, Set<String>> mapa = new HashMap<>();
        for (StatusContrato status : List.of(StatusContrato.RASCUNHO, StatusContrato.AGUARDANDO_ASSINATURA,
                StatusContrato.ASSINADO)) {
            for (Contrato c : contratos.listar(null, status, 1000)) {
                mapa.computeIfAbsent(c.empresaId(), k -> new TreeSet<>()).add(status.name());
            }
        }
        return mapa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResumoDoContrato> resumosParaOPainel() {
        List<ResumoDoContrato> resumos = new ArrayList<>();
        for (StatusContrato status : List.of(StatusContrato.AGUARDANDO_ASSINATURA, StatusContrato.ASSINADO,
                StatusContrato.ATIVO)) {
            for (Contrato c : contratos.listar(null, status, 1000)) {
                // Entrada no status atual: a última mudança para ele na linha do tempo.
                Instant desde = c.historico().stream()
                        .filter(m -> m.para() == status)
                        .map(MudancaDeStatus::em)
                        .max(Comparator.naturalOrder())
                        .orElse(c.atualizadoEm());
                resumos.add(new ResumoDoContrato(c.id(), c.empresaId(), c.numero(), status.name(), desde,
                        c.condicoes().vigenciaInicio(), c.valorMensalTotal(), c.valorImplantacaoTotal(), c.ativadoEm()));
            }
        }
        return resumos;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContratoEmVigor> emVigor() {
        return contratos.listar(null, StatusContrato.ATIVO, 10_000).stream()
                .map(c -> new ContratoEmVigor(c.id(), c.empresaId(), c.numero(), c.condicoes().vigenciaInicio(),
                        c.condicoes().vigenciaFim(), c.condicoes().renovacaoAutomatica(), c.valorMensalTotal(),
                        c.valorImplantacaoTotal()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AguardandoAceite> aguardandoAceite() {
        return contratos.listar(null, StatusContrato.AGUARDANDO_ASSINATURA, 1000).stream()
                .map(c -> new AguardandoAceite(c.id(), c.empresaId(), c.numero(), c.historico().stream()
                        .filter(m -> m.para() == StatusContrato.AGUARDANDO_ASSINATURA)
                        .map(MudancaDeStatus::em)
                        .max(java.util.Comparator.naturalOrder())
                        .orElse(c.atualizadoEm())))
                .sorted(java.util.Comparator.comparing(AguardandoAceite::desde))
                .toList();
    }
}

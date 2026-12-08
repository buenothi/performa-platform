package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Contrato de uma empresa cliente: máquina de estados explícita, sem framework. O tenant é a própria empresa.
 *
 * <pre>
 * RASCUNHO ──enviar──▶ AGUARDANDO_ASSINATURA ──aceitar──▶ ASSINADO ──ativar──▶ ATIVO
 *    ▲                        │
 *    └────────reabrir─────────┤
 * RASCUNHO / AGUARDANDO ──cancelar ou recusar──▶ CANCELADO
 * </pre>
 */
public final class Contrato {

    static final int MAXIMO_DE_ITENS = 50;

    private final UUID id;
    private final UUID empresaId;
    private final String numero;
    private StatusContrato status;
    private UUID modeloVersaoId;
    private UUID signatarioId;
    private CondicoesDoContrato condicoes;
    private List<ItemDoContrato> itens = List.of();
    private Map<String, String> variaveisManuais = Map.of();
    private DocumentoDoContrato documento;
    private Instant ativadoEm;
    private final List<MudancaDeStatus> historico = new ArrayList<>();
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    private Contrato(UUID id, UUID empresaId, String numero, Instant criadoEm, String criadoPor, long versao) {
        this.id = Objects.requireNonNull(id);
        this.empresaId = Objects.requireNonNull(empresaId);
        this.numero = Objects.requireNonNull(numero);
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.versao = versao;
    }

    public static Contrato novo(UUID id, UUID empresaId, String numero, UUID modeloVersaoId, DadosDoContrato dados,
                                Ator ator, Instant agora) {
        Contrato c = new Contrato(id, empresaId, numero, agora, ator.id(), 0);
        c.status = StatusContrato.RASCUNHO;
        c.aplicar(modeloVersaoId, dados);
        c.atualizadoEm = agora;
        c.atualizadoPor = ator.id();
        c.historico.add(new MudancaDeStatus(null, StatusContrato.RASCUNHO, null, ator.id(), ator.tipo(), agora));
        return c;
    }

    /** Reconstrói um contrato já guardado, sem revalidar. */
    public static Contrato reconstituir(UUID id, UUID empresaId, String numero, StatusContrato status,
                                        UUID modeloVersaoId, UUID signatarioId, CondicoesDoContrato condicoes,
                                        List<ItemDoContrato> itens, Map<String, String> variaveisManuais,
                                        DocumentoDoContrato documento, Instant ativadoEm,
                                        List<MudancaDeStatus> historico, Instant criadoEm, String criadoPor,
                                        Instant atualizadoEm, String atualizadoPor, long versao) {
        Contrato c = new Contrato(id, empresaId, numero, criadoEm, criadoPor, versao);
        c.status = status;
        c.modeloVersaoId = modeloVersaoId;
        c.signatarioId = signatarioId;
        c.condicoes = condicoes;
        c.itens = List.copyOf(itens);
        c.variaveisManuais = Map.copyOf(variaveisManuais);
        c.documento = documento;
        c.ativadoEm = ativadoEm;
        c.historico.addAll(historico);
        c.atualizadoEm = atualizadoEm;
        c.atualizadoPor = atualizadoPor;
        return c;
    }

    /** Só o rascunho é editável. */
    public void editar(UUID novoModeloVersaoId, DadosDoContrato dados, Ator ator, Instant agora) {
        exigir(StatusContrato.RASCUNHO, "Só um contrato em rascunho pode ser editado");
        aplicar(novoModeloVersaoId, dados);
        tocar(ator, agora);
    }

    /**
     * O que impede o envio e depende só do contrato. Signatário e cadastro da empresa são conferidos pela aplicação,
     * que os conhece.
     */
    public List<String> pendencias(VersaoDoModelo modelo) {
        List<String> p = new ArrayList<>();
        if (itens.isEmpty()) {
            p.add("Inclua pelo menos um item no contrato");
        }
        if (condicoes.vigenciaInicio() == null) {
            p.add("Informe o início da vigência");
        }
        for (String nome : modelo.variaveisManuais()) {
            String valor = variaveisManuais.get(nome);
            if (valor == null || valor.isBlank()) {
                p.add("Preencha o campo \"" + nome + "\" exigido pelo modelo");
            }
        }
        return p;
    }

    /** Congela o documento gerado e libera para o cliente aceitar. */
    public void enviarParaAssinatura(DocumentoDoContrato gerado, Ator ator, Instant agora) {
        exigir(StatusContrato.RASCUNHO, "Só um contrato em rascunho pode ser enviado");
        if (!gerado.modeloVersaoId().equals(modeloVersaoId)) {
            throw new IllegalArgumentException("Documento gerado com outra versão do modelo");
        }
        this.documento = gerado;
        mudar(StatusContrato.AGUARDANDO_ASSINATURA, null, ator, agora);
    }

    /** Volta para rascunho para corrigir algo. O documento enviado deixa de valer. */
    public void reabrir(String motivo, Ator ator, Instant agora) {
        exigir(StatusContrato.AGUARDANDO_ASSINATURA, "Só um contrato aguardando assinatura pode ser reaberto");
        this.documento = null;
        mudar(StatusContrato.RASCUNHO, obrigatorio(motivo, "Informe por que o contrato foi reaberto"), ator, agora);
    }

    /** Aceite simples do cliente. Só vale para o documento que ele viu (mesmo hash). */
    public void registrarAceite(DocumentoDoContrato.Aceite aceite, Ator ator, Instant agora) {
        exigir(StatusContrato.AGUARDANDO_ASSINATURA, "Este contrato não está aguardando assinatura");
        if (!documento.hashSha256().equalsIgnoreCase(aceite.hashConfirmado())) {
            throw new DocumentoDivergenteException();
        }
        this.documento = documento.comAceite(aceite);
        mudar(StatusContrato.ASSINADO, null, ator, agora);
    }

    /** A vigência já começou em {@code hoje}? Então o contrato assinado pode entrar em vigor. */
    public boolean prontoParaAtivar(LocalDate hoje) {
        return status == StatusContrato.ASSINADO && !condicoes.vigenciaInicio().isAfter(hoje);
    }

    public void ativar(Ator ator, Instant agora) {
        exigir(StatusContrato.ASSINADO, "Só um contrato assinado pode ser ativado");
        this.ativadoEm = agora;
        mudar(StatusContrato.ATIVO, null, ator, agora);
    }

    /** Desistência (time Performa) ou recusa (cliente) antes da assinatura. */
    public void cancelar(String motivo, Ator ator, Instant agora) {
        if (status != StatusContrato.RASCUNHO && status != StatusContrato.AGUARDANDO_ASSINATURA) {
            throw new TransicaoInvalidaException("Só dá para cancelar antes da assinatura");
        }
        mudar(StatusContrato.CANCELADO, obrigatorio(motivo, "Informe o motivo do cancelamento"), ator, agora);
    }

    public BigDecimal valorMensalTotal() {
        return itens.stream().map(ItemDoContrato::valorMensal).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    public BigDecimal valorImplantacaoTotal() {
        return itens.stream().map(ItemDoContrato::valorImplantacao)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    /** O cliente só vê o contrato depois que ele foi enviado. */
    public boolean visivelAoCliente() {
        return status != StatusContrato.RASCUNHO && (status != StatusContrato.CANCELADO || foiEnviado());
    }

    private boolean foiEnviado() {
        return historico.stream().anyMatch(m -> m.para() == StatusContrato.AGUARDANDO_ASSINATURA);
    }

    private void aplicar(UUID novoModeloVersaoId, DadosDoContrato dados) {
        Objects.requireNonNull(dados, "Dados do contrato obrigatórios");
        if (novoModeloVersaoId == null) {
            throw new IllegalArgumentException("Escolha o modelo do contrato");
        }
        if (dados.condicoes() == null) {
            throw new IllegalArgumentException("Condições do contrato obrigatórias");
        }
        List<ItemDoContrato> novos = dados.itens() == null ? List.of() : List.copyOf(dados.itens());
        if (novos.size() > MAXIMO_DE_ITENS) {
            throw new IllegalArgumentException("Contrato com itens demais");
        }
        Map<String, String> manuais = new LinkedHashMap<>();
        if (dados.variaveisManuais() != null) {
            dados.variaveisManuais().forEach((k, v) -> {
                if (!CatalogoDeVariaveis.manual(CatalogoDeVariaveis.PREFIXO_MANUAL + k)) {
                    throw new IllegalArgumentException("Nome de campo inválido: " + k);
                }
                if (v != null && v.length() > 5000) {
                    throw new IllegalArgumentException("Campo \"" + k + "\" muito longo");
                }
                if (v != null && !v.isBlank()) {
                    manuais.put(k, v.trim());
                }
            });
        }
        this.modeloVersaoId = novoModeloVersaoId;
        this.signatarioId = dados.signatarioId();
        this.condicoes = dados.condicoes();
        this.itens = novos;
        this.variaveisManuais = Map.copyOf(manuais);
    }

    private void mudar(StatusContrato para, String motivo, Ator ator, Instant agora) {
        historico.add(new MudancaDeStatus(status, para, motivo, ator.id(), ator.tipo(), agora));
        this.status = para;
        tocar(ator, agora);
    }

    private void tocar(Ator ator, Instant agora) {
        this.atualizadoEm = agora;
        this.atualizadoPor = ator.id();
    }

    private void exigir(StatusContrato esperado, String mensagem) {
        if (status != esperado) {
            throw new TransicaoInvalidaException(mensagem);
        }
    }

    private static String obrigatorio(String texto, String mensagem) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException(mensagem);
        }
        if (texto.length() > 1000) {
            throw new IllegalArgumentException("Motivo muito longo");
        }
        return texto.trim();
    }

    public UUID id() { return id; }
    public UUID empresaId() { return empresaId; }
    public String numero() { return numero; }
    public StatusContrato status() { return status; }
    public UUID modeloVersaoId() { return modeloVersaoId; }
    public UUID signatarioId() { return signatarioId; }
    public CondicoesDoContrato condicoes() { return condicoes; }
    public List<ItemDoContrato> itens() { return itens; }
    public Map<String, String> variaveisManuais() { return variaveisManuais; }
    public DocumentoDoContrato documento() { return documento; }
    public Instant ativadoEm() { return ativadoEm; }
    public List<MudancaDeStatus> historico() { return List.copyOf(historico); }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }

    /** O que o comercial preenche no rascunho. */
    public record DadosDoContrato(UUID signatarioId, CondicoesDoContrato condicoes, List<ItemDoContrato> itens,
                                  Map<String, String> variaveisManuais) {
    }

    /**
     * Quem fez a ação.
     *
     * @param tipo OPERADOR, CLIENTE ou SISTEMA
     */
    public record Ator(String id, String tipo) {

        public static final Ator SISTEMA = new Ator("sistema", "SISTEMA");
    }
}

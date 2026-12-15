package br.com.performacloud.platform.core.notificacoes.internal.aplicacao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.contratos.Contratos;
import br.com.performacloud.platform.core.painel.PainelDoTime;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Mensagem;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.RegraDeAlerta;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.RegraRepositorio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.TipoDeAlerta;

/**
 * Regras de alerta (Configurações &gt; Alertas) e o que dispara cada uma: eventos dos outros módulos e as
 * verificações diárias. Monta o texto e põe na {@link FilaDeEnvios}; quem entrega é a fila.
 */
@Service
@Transactional
public class AlertasService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final Map<String, String> PASSOS = Map.of(
            "ACEITE_DO_CONTRATO", "aceite do contrato pelo cliente",
            "INICIO_DA_VIGENCIA", "início da vigência do contrato",
            "COMPLETAR_CADASTRO", "completar o cadastro",
            "ENVIAR_CONTRATO", "revisar e enviar o contrato",
            "CRIAR_CONTRATO", "montar o contrato",
            "AVANCAR_ESTAGIO", "avançar o estágio");

    private static final Map<String, String> CANAIS = Map.of(
            "FACEBOOK", "Facebook", "INSTAGRAM", "Instagram", "LINKEDIN", "LinkedIn", "WHATSAPP", "WhatsApp",
            "GOOGLE", "Google", "SITE", "página de captura", "INDICACAO", "indicação", "EVENTO", "evento",
            "OUTRO", "outro canal");

    private final RegraRepositorio regras;
    private final FilaDeEnvios fila;
    private final Empresas empresas;
    private final Contratos contratos;
    private final PainelDoTime painel;
    private final Clock clock;
    private final String enderecoManager;

    AlertasService(RegraRepositorio regras, FilaDeEnvios fila, Empresas empresas, Contratos contratos, PainelDoTime painel,
                   Clock clock, @Value("${performa.notificacoes.endereco-service-manager:http://localhost:8081}") String enderecoManager) {
        this.regras = regras;
        this.fila = fila;
        this.empresas = empresas;
        this.contratos = contratos;
        this.painel = painel;
        this.clock = clock;
        this.enderecoManager = enderecoManager.replaceAll("/+$", "");
    }

    // ---- Regras (tela) ----

    @Transactional(readOnly = true)
    public List<RegraDeAlerta> regras() {
        return Arrays.stream(TipoDeAlerta.values()).map(this::regra).toList();
    }

    @Transactional(readOnly = true)
    public RegraDeAlerta regra(TipoDeAlerta tipo) {
        return regras.buscar(tipo).orElseGet(() -> RegraDeAlerta.nova(tipo));
    }

    public RegraDeAlerta alterar(TipoDeAlerta tipo, long versaoEsperada, boolean ativa, Integer dias, List<Destino> destinos) {
        RegraDeAlerta r = regra(tipo);
        if (r.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Alerta " + tipo.nome(), null);
        }
        r.alterar(ativa, dias, destinos, TenantContext.exigir().usuarioId(), clock.instant());
        return regras.salvar(r);
    }

    // ---- Por evento ----
    // Chamados depois do commit de quem publicou o evento: REQUIRES_NEW para não pegar carona na transação (e na
    // conexão, com o tenant de quem publicou) que já terminou.

    /** Contrato mudou de status: enviado, aceito, devolvido com pedido de ajustes ou ativado. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void statusDoContrato(UUID eventId, UUID empresaId, UUID contratoId, String numero, String de, String para,
                                 boolean peloCliente) {
        String empresa = nomeDa(empresaId);
        String link = enderecoManager + "/contratos/" + contratoId + "?empresaId=" + empresaId;
        if ("AGUARDANDO_ASSINATURA".equals(para)) {
            disparar(TipoDeAlerta.CONTRATO_ENVIADO, eventId.toString(), new Mensagem(
                    "Contrato " + numero + " enviado para aceite",
                    empresa + " recebeu o contrato " + numero + " para aceite no Smart Cloud.", link));
        } else if ("ASSINADO".equals(para)) {
            disparar(TipoDeAlerta.CONTRATO_ACEITO, eventId.toString(), new Mensagem(
                    "Contrato " + numero + " aceito",
                    empresa + " aceitou o contrato " + numero + ". Ele entra em vigor no início da vigência.", link));
        } else if ("ATIVO".equals(para)) {
            disparar(TipoDeAlerta.CONTRATO_ATIVADO, eventId.toString(), new Mensagem(
                    "Contrato " + numero + " em vigor",
                    "O contrato " + numero + " de " + empresa + " entrou em vigor e a empresa passou a cliente ativo.", link));
        } else if ("AGUARDANDO_ASSINATURA".equals(de) && "RASCUNHO".equals(para) && peloCliente) {
            disparar(TipoDeAlerta.AJUSTES_PEDIDOS, eventId.toString(), new Mensagem(
                    empresa + " pediu ajustes no contrato " + numero,
                    "O contrato voltou para rascunho. O pedido do cliente está na linha do tempo do contrato.", link));
        }
    }

    /** Empresa suspensa ou encerrada (os outros estágios não alertam). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void estagioDaEmpresa(UUID eventId, UUID empresaId, String para, String motivo) {
        if (!"SUSPENSO".equals(para) && !"ENCERRADO".equals(para)) {
            return;
        }
        String empresa = nomeDa(empresaId);
        disparar(TipoDeAlerta.EMPRESA_SUSPENSA_OU_ENCERRADA, eventId.toString(), new Mensagem(
                empresa + " foi " + ("SUSPENSO".equals(para) ? "suspensa" : "encerrada"),
                motivo == null || motivo.isBlank() ? "Sem motivo informado." : "Motivo: " + motivo,
                enderecoManager + "/empresas/" + empresaId));
    }

    /** Lead chegou pela página de captura ou por anúncio (ou voltou a preencher, com o lead ainda em aberto). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void leadRecebido(UUID eventId, UUID leadId, String nome, String empresa, String canal, String campanha,
                             String responsavel, boolean repetido) {
        String quem = nome + (empresa == null || empresa.isBlank() ? "" : " (" + empresa + ")");
        String origem = CANAIS.getOrDefault(canal, canal) + (campanha == null || campanha.isBlank() ? ""
                : ", campanha " + campanha);
        String texto = repetido
                ? quem + " preencheu o formulário de novo (" + origem + "). O lead já está no funil"
                        + (responsavel == null ? ", sem responsável." : ", com " + responsavel + ".")
                : "Veio por " + origem + ". "
                        + (responsavel == null ? "Ninguém no rodízio: escolha um responsável." : "Responsável: " + responsavel + ".");
        disparar(TipoDeAlerta.LEAD_RECEBIDO, eventId.toString(), new Mensagem(
                (repetido ? "Lead voltou: " : "Lead novo: ") + quem, texto, enderecoManager + "/vendas/leads/" + leadId));
    }

    // ---- Diários ----

    /** Aceite atrasado, empresa parada e resumo do dia. Cada aviso sai uma vez (a chave evita repetir). */
    public void verificacoesDiarias() {
        Instant agora = clock.instant();
        LocalDate hoje = LocalDate.ofInstant(agora, FUSO);
        List<Contratos.AguardandoAceite> aguardando = contratos.aguardandoAceite();
        List<PainelDoTime.EmpresaNoCiclo> noCiclo = painel.empresasNoCiclo();

        RegraDeAlerta atraso = regra(TipoDeAlerta.ACEITE_ATRASADO);
        if (atraso.ativa()) {
            Map<UUID, String> nomes = empresas.razoesSociais(aguardando.stream().map(Contratos.AguardandoAceite::empresaId).toList());
            for (Contratos.AguardandoAceite a : aguardando) {
                long dias = Duration.between(a.desde(), agora).toDays();
                if (dias >= atraso.dias()) {
                    fila.enfileirar("ACEITE_ATRASADO:" + a.contratoId() + ":" + a.desde().toEpochMilli(),
                            TipoDeAlerta.ACEITE_ATRASADO.name(), atraso.destinos(), new Mensagem(
                                    "Contrato " + a.numero() + " aguarda aceite há " + dias + " dias",
                                    nomes.getOrDefault(a.empresaId(), "A empresa") + " ainda não aceitou o contrato. Vale um contato com o signatário.",
                                    enderecoManager + "/contratos/" + a.contratoId() + "?empresaId=" + a.empresaId()));
                }
            }
        }

        RegraDeAlerta parada = regra(TipoDeAlerta.EMPRESA_PARADA);
        if (parada.ativa()) {
            for (PainelDoTime.EmpresaNoCiclo e : noCiclo) {
                if (e.diasParada() >= parada.dias()) {
                    fila.enfileirar("EMPRESA_PARADA:" + e.id() + ":" + e.atualizadoEm().toEpochMilli(),
                            TipoDeAlerta.EMPRESA_PARADA.name(), parada.destinos(), new Mensagem(
                                    e.nome() + " está parada há " + e.diasParada() + " dias",
                                    "Próximo passo: " + PASSOS.getOrDefault(e.proximoPasso(), e.proximoPasso()) + " (com "
                                            + ("CLIENTE".equals(e.comQuem()) ? "o cliente" : "o time") + ").",
                                    enderecoManager + "/empresas/" + e.id()));
                }
            }
        }

        RegraDeAlerta resumo = regra(TipoDeAlerta.RESUMO_DIARIO);
        if (resumo.ativa()) {
            int limiteParada = parada.dias() == null ? TipoDeAlerta.EMPRESA_PARADA.diasPadrao() : parada.dias();
            long comCliente = noCiclo.stream().filter(e -> "CLIENTE".equals(e.comQuem())).count();
            long paradas = noCiclo.stream().filter(e -> e.diasParada() >= limiteParada).count();
            String texto = noCiclo.size() + (noCiclo.size() == 1 ? " empresa" : " empresas") + " no ciclo: " + comCliente
                    + " com o cliente e " + (noCiclo.size() - comCliente) + " com o time.\n"
                    + paradas + " parada(s) há " + limiteParada + " dias ou mais.\n"
                    + aguardando.size() + " contrato(s) aguardando aceite.";
            fila.enfileirar("RESUMO_DIARIO:" + hoje, TipoDeAlerta.RESUMO_DIARIO.name(), resumo.destinos(),
                    new Mensagem("Resumo do dia " + DIA.format(hoje), texto, enderecoManager + "/"));
        }
    }

    private void disparar(TipoDeAlerta tipo, String chave, Mensagem mensagem) {
        RegraDeAlerta r = regra(tipo);
        if (r.ativa()) {
            fila.enfileirar(tipo.name() + ":" + chave, tipo.name(), r.destinos(), mensagem);
        }
    }

    private String nomeDa(UUID empresaId) {
        return empresas.razoesSociais(Set.of(empresaId)).getOrDefault(empresaId, "Empresa");
    }

    public String enderecoManager() {
        return enderecoManager;
    }
}

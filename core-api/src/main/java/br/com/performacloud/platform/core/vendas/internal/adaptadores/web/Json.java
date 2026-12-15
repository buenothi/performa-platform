package br.com.performacloud.platform.core.vendas.internal.adaptadores.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

import br.com.performacloud.platform.core.vendas.internal.aplicacao.VendasService.LeadNoFunil;
import br.com.performacloud.platform.core.vendas.internal.aplicacao.VendasService.TarefaComLead;
import br.com.performacloud.platform.core.vendas.internal.dominio.Canal;
import br.com.performacloud.platform.core.vendas.internal.dominio.EstagioDoLead;
import br.com.performacloud.platform.core.vendas.internal.dominio.Interacao;
import br.com.performacloud.platform.core.vendas.internal.dominio.Lead;
import br.com.performacloud.platform.core.vendas.internal.dominio.Origem;
import br.com.performacloud.platform.core.vendas.internal.dominio.Pessoa;
import br.com.performacloud.platform.core.vendas.internal.dominio.Tarefa;
import br.com.performacloud.platform.core.vendas.internal.dominio.TipoDeInteracao;
import br.com.performacloud.platform.core.vendas.internal.dominio.TipoDeTarefa;

/** Formatos de entrada e saída da API de vendas (docs/api/openapi.yaml). */
final class Json {

    private Json() {
    }

    /** Quem está agindo: o {@code sub} e o nome que vieram no token. */
    static Pessoa autor(Jwt jwt) {
        return new Pessoa(jwt.getSubject(), jwt.getClaimAsString("name"));
    }

    static String etag(long versao) {
        return "\"" + versao + "\"";
    }

    static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    static <E extends Enum<E>> E enumeracao(Class<E> tipo, String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(tipo, valor.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(campo + " inválido: " + valor);
        }
    }

    record PessoaJson(String id, String nome) {

        static PessoaJson de(Pessoa p) {
            return p == null ? null : new PessoaJson(p.id(), p.nome());
        }
    }

    record LeadRequest(String nome, String empresa, String documento, String cargo, String email, String telefone,
                       String whatsapp, String canal, String campanha, BigDecimal valorEstimado, String observacoes,
                       String responsavelId, String responsavelNome) {

        Lead.Dados dados() {
            return new Lead.Dados(nome, empresa, documento, cargo, email, telefone, whatsapp,
                    enumeracao(Canal.class, canal, "Canal"), campanha, valorEstimado, observacoes);
        }

        Pessoa responsavel() {
            return Pessoa.opcional(responsavelId, responsavelNome);
        }
    }

    record LeadResponse(UUID id, String nome, String empresa, String documento, String cargo, String email,
                        String telefone, String whatsapp, Canal canal, String campanha, BigDecimal valorEstimado,
                        String observacoes, EstagioDoLead estagio, Instant estagioDesde, String motivoPerda,
                        PessoaJson responsavel, UUID empresaId, boolean capturado, OrigemJson origem, Instant criadoEm,
                        Instant atualizadoEm, long versao, Instant proximaTarefaEm, int tarefasAbertas,
                        int tarefasAtrasadas) {

        static LeadResponse de(Lead l) {
            return de(l, null, 0, 0);
        }

        static LeadResponse de(LeadNoFunil f) {
            return de(f.lead(), f.tarefas().proximaEm(), f.tarefas().abertas(), f.tarefas().atrasadas());
        }

        private static LeadResponse de(Lead l, Instant proxima, int abertas, int atrasadas) {
            return new LeadResponse(l.id(), l.nome(), l.empresa(), l.documento(), l.cargo(), l.email(), l.telefone(),
                    l.whatsapp(), l.canal(), l.campanha(), l.valorEstimado(), l.observacoes(), l.estagio(),
                    l.estagioDesde(), l.motivoPerda(), PessoaJson.de(l.responsavel()), l.empresaId(),
                    l.idExterno() != null || l.origem() != null || CapturaPublicaController.USUARIO.equals(l.criadoPor()),
                    OrigemJson.de(l.origem()), l.criadoEm(), l.atualizadoEm(), l.versao(), proxima, abertas, atrasadas);
        }
    }

    /** Parâmetros UTM de onde o lead veio. */
    record OrigemJson(String utmSource, String utmMedium, String utmCampaign, String utmContent) {

        static OrigemJson de(Origem o) {
            return o == null ? null : new OrigemJson(o.source(), o.medium(), o.campaign(), o.content());
        }
    }

    record MoverRequest(String estagio, String motivo) {
    }

    record ConverterRequest(UUID empresaId) {
    }

    record InteracaoRequest(String tipo, String descricao) {
    }

    record InteracaoResponse(UUID id, TipoDeInteracao tipo, String descricao, PessoaJson autor, Instant em) {

        static InteracaoResponse de(Interacao i) {
            return new InteracaoResponse(i.id(), i.tipo(), i.descricao(), PessoaJson.de(i.autor()), i.em());
        }
    }

    record TarefaRequest(String tipo, String titulo, Instant venceEm, String responsavelId, String responsavelNome) {

        Tarefa.Dados dados() {
            return new Tarefa.Dados(enumeracao(TipoDeTarefa.class, tipo, "Tipo de tarefa"), titulo, venceEm,
                    Pessoa.opcional(responsavelId, responsavelNome));
        }
    }

    record ConcluirRequest(String nota) {
    }

    record LeadDaTarefa(UUID id, String nome, String empresa, EstagioDoLead estagio) {
    }

    record TarefaResponse(UUID id, UUID leadId, TipoDeTarefa tipo, String titulo, Instant venceEm,
                          PessoaJson responsavel, Instant concluidaEm, Instant criadoEm, LeadDaTarefa lead) {

        static TarefaResponse de(Tarefa t) {
            return de(t, null);
        }

        static TarefaResponse de(TarefaComLead c) {
            Tarefa t = c.tarefa();
            return de(t, new LeadDaTarefa(t.leadId(), c.leadNome(), c.leadEmpresa(), c.leadEstagio()));
        }

        private static TarefaResponse de(Tarefa t, LeadDaTarefa lead) {
            return new TarefaResponse(t.id(), t.leadId(), t.tipo(), t.titulo(), t.venceEm(),
                    PessoaJson.de(t.responsavel()), t.concluidaEm(), t.criadoEm(), lead);
        }
    }
}

package br.com.performacloud.platform.core.vendas.internal.adaptadores.persistencia;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.vendas.internal.dominio.Canal;
import br.com.performacloud.platform.core.vendas.internal.dominio.EstagioDoLead;
import br.com.performacloud.platform.core.vendas.internal.dominio.Interacao;
import br.com.performacloud.platform.core.vendas.internal.dominio.Lead;
import br.com.performacloud.platform.core.vendas.internal.dominio.LeadRepositorio;
import br.com.performacloud.platform.core.vendas.internal.dominio.Origem;
import br.com.performacloud.platform.core.vendas.internal.dominio.Pessoa;
import br.com.performacloud.platform.core.vendas.internal.dominio.Tarefa;
import br.com.performacloud.platform.core.vendas.internal.dominio.TipoDeInteracao;
import br.com.performacloud.platform.core.vendas.internal.dominio.TipoDeTarefa;

/** Adaptador JDBC da porta {@link LeadRepositorio}. */
@Repository
class LeadJdbc implements LeadRepositorio {

    private static final String SELECT_LEAD = """
            select id, nome, empresa, documento, cargo, email, telefone, whatsapp, canal, campanha, id_externo,
                   utm_source, utm_medium, utm_campaign, utm_content, valor_estimado, observacoes, estagio,
                   estagio_desde, motivo_perda, responsavel_id, responsavel_nome,
                   empresa_id, criado_em, criado_por, atualizado_em, atualizado_por, versao
              from vendas.lead
            """;

    private static final String SELECT_TAREFA = """
            select id, lead_id, tipo, titulo, vence_em, responsavel_id, responsavel_nome, concluida_em, concluida_por,
                   criado_em, criado_por, versao
              from vendas.tarefa
            """;

    private final JdbcClient jdbc;

    LeadJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- leads

    @Override
    public List<Lead> listar(Filtro f) {
        String like = f.busca() == null ? null : "%" + f.busca().replace("\\", "\\\\").replace("%", "\\%")
                .replace("_", "\\_") + "%";
        return jdbc.sql(SELECT_LEAD + """
                         where (cast(:estagio as varchar) is null or estagio = :estagio)
                           and (cast(:canal as varchar) is null or canal = :canal)
                           and (cast(:resp as varchar) is null or responsavel_id = :resp)
                           and (cast(:busca as varchar) is null or lower(nome) like :busca or lower(coalesce(empresa, '')) like :busca
                                or lower(coalesce(email, '')) like :busca or lower(coalesce(campanha, '')) like :busca)
                         order by atualizado_em desc
                         limit :limite
                        """)
                .param("estagio", f.estagio() == null ? null : f.estagio().name())
                .param("canal", f.canal() == null ? null : f.canal().name())
                .param("resp", f.responsavelId())
                .param("busca", like)
                .param("limite", f.limite())
                .query((rs, i) -> lead(rs)).list();
    }

    @Override
    public Optional<Lead> buscar(UUID id) {
        return jdbc.sql(SELECT_LEAD + " where id = :id").param("id", id).query((rs, i) -> lead(rs)).optional();
    }

    @Override
    public Optional<Lead> buscarPorIdExterno(Canal canal, String idExterno) {
        return jdbc.sql(SELECT_LEAD + " where canal = :canal and id_externo = :ext")
                .param("canal", canal.name()).param("ext", idExterno)
                .query((rs, i) -> lead(rs)).optional();
    }

    @Override
    public Optional<Lead> buscarEmAbertoPorContato(String whatsapp, String email) {
        if (whatsapp == null && email == null) {
            return Optional.empty();
        }
        return jdbc.sql(SELECT_LEAD + """
                         where estagio not in ('GANHO', 'PERDIDO')
                           and ((cast(:whatsapp as varchar) is not null and whatsapp = :whatsapp)
                                or (cast(:email as varchar) is not null and email = :email))
                         order by criado_em desc
                         limit 1
                        """)
                .param("whatsapp", whatsapp).param("email", email)
                .query((rs, i) -> lead(rs)).optional();
    }

    @Override
    public Lead salvar(Lead l, boolean novo) {
        String sql = novo ? """
                insert into vendas.lead (id, nome, empresa, documento, cargo, email, telefone, whatsapp, canal, campanha,
                    id_externo, utm_source, utm_medium, utm_campaign, utm_content, valor_estimado, observacoes, estagio,
                    estagio_desde, motivo_perda, responsavel_id, responsavel_nome, empresa_id, criado_em, criado_por,
                    atualizado_em, atualizado_por, versao)
                values (:id, :nome, :empresa, :documento, :cargo, :email, :telefone, :whatsapp, :canal, :campanha,
                    :externo, :utmSource, :utmMedium, :utmCampaign, :utmContent, :valor, :obs, :estagio, :desde, :motivo,
                    :respId, :respNome, :empresaId, :criadoEm,
                    :criadoPor, :em, :por, 0)
                """ : """
                update vendas.lead set nome = :nome, empresa = :empresa, documento = :documento, cargo = :cargo,
                    email = :email, telefone = :telefone, whatsapp = :whatsapp, canal = :canal, campanha = :campanha,
                    valor_estimado = :valor, observacoes = :obs, estagio = :estagio, estagio_desde = :desde,
                    motivo_perda = :motivo, responsavel_id = :respId, responsavel_nome = :respNome,
                    empresa_id = :empresaId, atualizado_em = :em, atualizado_por = :por, versao = versao + 1
                 where id = :id and versao = :versao
                """;
        int linhas = jdbc.sql(sql)
                .param("id", l.id()).param("nome", l.nome()).param("empresa", l.empresa())
                .param("documento", l.documento()).param("cargo", l.cargo()).param("email", l.email())
                .param("telefone", l.telefone()).param("whatsapp", l.whatsapp()).param("canal", l.canal().name())
                .param("campanha", l.campanha()).param("externo", l.idExterno()).param("valor", l.valorEstimado())
                .param("utmSource", l.origem() == null ? null : l.origem().source())
                .param("utmMedium", l.origem() == null ? null : l.origem().medium())
                .param("utmCampaign", l.origem() == null ? null : l.origem().campaign())
                .param("utmContent", l.origem() == null ? null : l.origem().content())
                .param("obs", l.observacoes()).param("estagio", l.estagio().name())
                .param("desde", Timestamp.from(l.estagioDesde())).param("motivo", l.motivoPerda())
                .param("respId", l.responsavel() == null ? null : l.responsavel().id())
                .param("respNome", l.responsavel() == null ? null : l.responsavel().nome())
                .param("empresaId", l.empresaId()).param("criadoEm", Timestamp.from(l.criadoEm()))
                .param("criadoPor", l.criadoPor()).param("em", Timestamp.from(l.atualizadoEm()))
                .param("por", l.atualizadoPor()).param("versao", l.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Lead", l.id());
        }
        return buscar(l.id()).orElseThrow();
    }

    private static Lead lead(ResultSet rs) throws SQLException {
        Lead.Dados dados = new Lead.Dados(rs.getString("nome"), rs.getString("empresa"), rs.getString("documento"),
                rs.getString("cargo"), rs.getString("email"), rs.getString("telefone"), rs.getString("whatsapp"),
                Canal.valueOf(rs.getString("canal")), rs.getString("campanha"), rs.getBigDecimal("valor_estimado"),
                rs.getString("observacoes"));
        return new Lead(new Lead.Estado(rs.getObject("id", UUID.class), dados, rs.getString("id_externo"),
                Origem.de(rs.getString("utm_source"), rs.getString("utm_medium"), rs.getString("utm_campaign"),
                        rs.getString("utm_content")),
                EstagioDoLead.valueOf(rs.getString("estagio")), instante(rs, "estagio_desde"),
                rs.getString("motivo_perda"), Pessoa.opcional(rs.getString("responsavel_id"), rs.getString("responsavel_nome")),
                rs.getObject("empresa_id", UUID.class), instante(rs, "criado_em"), rs.getString("criado_por"),
                instante(rs, "atualizado_em"), rs.getString("atualizado_por"), rs.getLong("versao")));
    }

    // ---------------------------------------------------------------- tarefas

    @Override
    public List<Tarefa> tarefasDoLead(UUID leadId) {
        return jdbc.sql(SELECT_TAREFA + " where lead_id = :lead order by concluida_em nulls first, vence_em")
                .param("lead", leadId).query((rs, i) -> tarefa(rs)).list();
    }

    @Override
    public List<Tarefa> tarefasAbertas(String responsavelId, int limite) {
        return jdbc.sql(SELECT_TAREFA + """
                         where concluida_em is null and (cast(:resp as varchar) is null or responsavel_id = :resp)
                         order by vence_em limit :limite
                        """)
                .param("resp", responsavelId).param("limite", limite).query((rs, i) -> tarefa(rs)).list();
    }

    @Override
    public Map<UUID, ResumoDeTarefas> resumoDeTarefas(Collection<UUID> leadIds, Instant agora) {
        Map<UUID, ResumoDeTarefas> resumo = new HashMap<>();
        if (leadIds.isEmpty()) {
            return resumo;
        }
        jdbc.sql("""
                        select lead_id, min(vence_em) as proxima, count(*) as abertas,
                               count(*) filter (where vence_em < :agora) as atrasadas
                          from vendas.tarefa
                         where concluida_em is null and lead_id in (:ids)
                         group by lead_id
                        """)
                .param("agora", Timestamp.from(agora)).param("ids", leadIds)
                .query(rs -> {
                    resumo.put(rs.getObject("lead_id", UUID.class), new ResumoDeTarefas(instante(rs, "proxima"),
                            rs.getInt("abertas"), rs.getInt("atrasadas")));
                });
        return resumo;
    }

    @Override
    public Optional<Tarefa> buscarTarefa(UUID id) {
        return jdbc.sql(SELECT_TAREFA + " where id = :id").param("id", id).query((rs, i) -> tarefa(rs)).optional();
    }

    @Override
    public Tarefa salvarTarefa(Tarefa t, boolean nova) {
        String sql = nova ? """
                insert into vendas.tarefa (id, lead_id, tipo, titulo, vence_em, responsavel_id, responsavel_nome,
                    concluida_em, concluida_por, criado_em, criado_por, versao)
                values (:id, :lead, :tipo, :titulo, :vence, :respId, :respNome, :concluidaEm, :concluidaPor,
                    :criadoEm, :criadoPor, 0)
                """ : """
                update vendas.tarefa set tipo = :tipo, titulo = :titulo, vence_em = :vence, responsavel_id = :respId,
                    responsavel_nome = :respNome, concluida_em = :concluidaEm, concluida_por = :concluidaPor,
                    versao = versao + 1
                 where id = :id and versao = :versao
                """;
        int linhas = jdbc.sql(sql)
                .param("id", t.id()).param("lead", t.leadId()).param("tipo", t.tipo().name())
                .param("titulo", t.titulo()).param("vence", Timestamp.from(t.venceEm()))
                .param("respId", t.responsavel() == null ? null : t.responsavel().id())
                .param("respNome", t.responsavel() == null ? null : t.responsavel().nome())
                .param("concluidaEm", t.concluidaEm() == null ? null : Timestamp.from(t.concluidaEm()))
                .param("concluidaPor", t.concluidaPor()).param("criadoEm", Timestamp.from(t.criadoEm()))
                .param("criadoPor", t.criadoPor()).param("versao", t.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Tarefa", t.id());
        }
        return buscarTarefa(t.id()).orElseThrow();
    }

    @Override
    public void excluirTarefa(UUID id) {
        jdbc.sql("delete from vendas.tarefa where id = :id").param("id", id).update();
    }

    private static Tarefa tarefa(ResultSet rs) throws SQLException {
        return new Tarefa(rs.getObject("id", UUID.class), rs.getObject("lead_id", UUID.class),
                new Tarefa.Dados(TipoDeTarefa.valueOf(rs.getString("tipo")), rs.getString("titulo"),
                        instante(rs, "vence_em"),
                        Pessoa.opcional(rs.getString("responsavel_id"), rs.getString("responsavel_nome"))),
                instante(rs, "concluida_em"), rs.getString("concluida_por"), instante(rs, "criado_em"),
                rs.getString("criado_por"), rs.getLong("versao"));
    }

    // ---------------------------------------------------------------- interações

    @Override
    public List<Interacao> interacoes(UUID leadId) {
        return jdbc.sql("""
                        select id, lead_id, tipo, descricao, autor_id, autor_nome, em
                          from vendas.interacao where lead_id = :lead order by em desc, id desc
                        """)
                .param("lead", leadId)
                .query((rs, i) -> new Interacao(rs.getObject("id", UUID.class), rs.getObject("lead_id", UUID.class),
                        TipoDeInteracao.valueOf(rs.getString("tipo")), rs.getString("descricao"),
                        new Pessoa(rs.getString("autor_id"), rs.getString("autor_nome")), instante(rs, "em")))
                .list();
    }

    @Override
    public void registrar(Interacao i) {
        jdbc.sql("""
                        insert into vendas.interacao (id, lead_id, tipo, descricao, autor_id, autor_nome, em)
                        values (:id, :lead, :tipo, :descricao, :autorId, :autorNome, :em)
                        """)
                .param("id", i.id()).param("lead", i.leadId()).param("tipo", i.tipo().name())
                .param("descricao", i.descricao()).param("autorId", i.autor().id()).param("autorNome", i.autor().nome())
                .param("em", Timestamp.from(i.em()))
                .update();
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        Timestamp t = rs.getTimestamp(coluna);
        return t == null ? null : t.toInstant();
    }
}

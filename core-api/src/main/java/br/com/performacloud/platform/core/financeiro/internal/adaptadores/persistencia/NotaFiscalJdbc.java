package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.data;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.enumeracao;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.ts;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.uuid;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscalRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaNota;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

@Repository
class NotaFiscalJdbc implements NotaFiscalRepositorio {

    private static final String SELECT = """
            select id, cobranca_id, empresa_id, status, valor, descricao, competencia, gateway, id_externo, numero,
                   codigo_verificacao, pdf_url, xml_url, emitida_em, erro, motivo_cancelamento, lancamento_tributos_id,
                   criado_em, criado_por, atualizado_em, atualizado_por, versao
              from financeiro.nota_fiscal
            """;

    private final JdbcClient jdbc;

    NotaFiscalJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public NotaFiscal salvar(NotaFiscal n, boolean nova) {
        String sql = nova ? """
                insert into financeiro.nota_fiscal (id, cobranca_id, empresa_id, status, valor, descricao, competencia,
                    gateway, id_externo, numero, codigo_verificacao, pdf_url, xml_url, emitida_em, erro,
                    motivo_cancelamento, lancamento_tributos_id, criado_em, criado_por, atualizado_em, atualizado_por,
                    versao)
                values (:id, :cobranca, :empresa, :status, :valor, :descricao, :competencia, :gateway, :externo, :numero,
                    :codigo, :pdf, :xml, :emitida, :erro, :motivo, :tributos, :criadoEm, :criadoPor, :em, :por, 0)
                """ : """
                update financeiro.nota_fiscal set status = :status, id_externo = :externo, numero = :numero,
                    codigo_verificacao = :codigo, pdf_url = :pdf, xml_url = :xml, emitida_em = :emitida, erro = :erro,
                    motivo_cancelamento = :motivo, lancamento_tributos_id = :tributos, atualizado_em = :em,
                    atualizado_por = :por, versao = versao + 1
                 where id = :id and versao = :versao
                """;
        int linhas = jdbc.sql(sql).param("id", n.id()).param("cobranca", n.cobrancaId()).param("empresa", n.empresaId())
                .param("status", n.status().name()).param("valor", n.valor()).param("descricao", n.descricao())
                .param("competencia", data(n.competencia())).param("gateway", n.gateway().name())
                .param("externo", n.idExterno()).param("numero", n.numero()).param("codigo", n.codigoVerificacao())
                .param("pdf", n.pdfUrl()).param("xml", n.xmlUrl()).param("emitida", data(n.emitidaEm()))
                .param("erro", n.erro()).param("motivo", n.motivoCancelamento())
                .param("tributos", n.lancamentoTributosId()).param("criadoEm", ts(n.criadoEm()))
                .param("criadoPor", n.criadoPor()).param("em", ts(n.atualizadoEm())).param("por", n.atualizadoPor())
                .param("versao", n.versao()).update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Nota fiscal", n.id());
        }
        return buscar(n.id()).orElseThrow();
    }

    @Override
    public Optional<NotaFiscal> buscar(UUID id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query((rs, i) -> nota(rs)).optional();
    }

    @Override
    public Optional<NotaFiscal> porIdExterno(Gateway gateway, String idExterno) {
        return jdbc.sql(SELECT + " where gateway = :g and id_externo = :e").param("g", gateway.name())
                .param("e", idExterno).query((rs, i) -> nota(rs)).optional();
    }

    @Override
    public Optional<NotaFiscal> daCobranca(UUID cobrancaId) {
        return jdbc.sql(SELECT + " where cobranca_id = :c and status <> 'CANCELADA'").param("c", cobrancaId)
                .query((rs, i) -> nota(rs)).optional();
    }

    @Override
    public Map<UUID, NotaFiscal> dasCobrancas(Collection<UUID> cobrancaIds) {
        Map<UUID, NotaFiscal> m = new HashMap<>();
        if (cobrancaIds.isEmpty()) {
            return m;
        }
        jdbc.sql(SELECT + " where cobranca_id in (:ids) and status <> 'CANCELADA'").param("ids", cobrancaIds)
                .query((rs, i) -> nota(rs)).list().forEach(n -> m.put(n.cobrancaId(), n));
        return m;
    }

    @Override
    public List<NotaFiscal> listar(Filtro f) {
        return jdbc.sql(SELECT + """
                 where (cast(:status as varchar) is null or status = :status)
                   and (cast(:empresa as uuid) is null or empresa_id = :empresa)
                   and (cast(:de as date) is null or competencia >= :de)
                   and (cast(:ate as date) is null or competencia <= :ate)
                 order by competencia desc, criado_em desc
                 limit :limite
                """).param("status", f.status() == null ? null : f.status().name()).param("empresa", f.empresaId())
                .param("de", data(f.de())).param("ate", data(f.ate())).param("limite", f.limite())
                .query((rs, i) -> nota(rs)).list();
    }

    @Override
    public List<NotaFiscal> emAndamento() {
        return jdbc.sql(SELECT + " where status in ('AGENDADA', 'CANCELANDO') and id_externo is not null")
                .query((rs, i) -> nota(rs)).list();
    }

    @Override
    public List<UUID> cobrancasSemNota(LocalDate desde, boolean soRecebidas, int limite) {
        return jdbc.sql("""
                select c.id from financeiro.cobranca c
                 where c.competencia >= :desde
                   and c.status in (:status)
                   and not exists (select 1 from financeiro.nota_fiscal n
                                    where n.cobranca_id = c.id and n.status <> 'CANCELADA')
                 order by c.competencia, c.criado_em
                 limit :limite
                """).param("desde", data(desde))
                .param("status", soRecebidas ? List.of("RECEBIDA") : List.of("PENDENTE", "VENCIDA", "RECEBIDA"))
                .param("limite", limite).query(UUID.class).list();
    }

    private static NotaFiscal nota(ResultSet rs) throws SQLException {
        return new NotaFiscal(uuid(rs, "id"), uuid(rs, "cobranca_id"), uuid(rs, "empresa_id"),
                enumeracao(StatusDaNota.class, rs, "status"), rs.getBigDecimal("valor"), rs.getString("descricao"),
                data(rs, "competencia"), enumeracao(Gateway.class, rs, "gateway"), rs.getString("id_externo"),
                rs.getString("numero"), rs.getString("codigo_verificacao"), rs.getString("pdf_url"),
                rs.getString("xml_url"), data(rs, "emitida_em"), rs.getString("erro"),
                rs.getString("motivo_cancelamento"), uuid(rs, "lancamento_tributos_id"), instante(rs, "criado_em"),
                rs.getString("criado_por"), instante(rs, "atualizado_em"), rs.getString("atualizado_por"),
                rs.getLong("versao"));
    }
}

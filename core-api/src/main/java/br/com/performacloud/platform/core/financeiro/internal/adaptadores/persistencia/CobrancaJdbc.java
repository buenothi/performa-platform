package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.data;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.enumeracao;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.ts;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.uuid;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CobrancaRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.FormaDePagamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.TipoDeCobranca;

@Repository
class CobrancaJdbc implements CobrancaRepositorio {

    private static final String SELECT = """
            select id, empresa_id, contrato_id, contrato_numero, tipo, competencia, descricao, valor, vencimento, status,
                   forma_pagamento, gateway, id_externo, link_pagamento, enviada_em, erro_envio, recebida_em,
                   valor_recebido, tarifa, motivo_cancelamento, lancamento_emissao_id, lancamento_baixa_id, valor_baixado,
                   criado_em, criado_por, atualizado_em, atualizado_por, versao
              from financeiro.cobranca
            """;

    private final JdbcClient jdbc;

    CobrancaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Cobranca salvar(Cobranca c, boolean nova) {
        String sql = nova ? """
                insert into financeiro.cobranca (id, empresa_id, contrato_id, contrato_numero, tipo, competencia,
                    descricao, valor, vencimento, status, forma_pagamento, gateway, id_externo, link_pagamento,
                    enviada_em, erro_envio, recebida_em, valor_recebido, tarifa, motivo_cancelamento,
                    lancamento_emissao_id, lancamento_baixa_id, valor_baixado, criado_em, criado_por, atualizado_em,
                    atualizado_por, versao)
                values (:id, :empresa, :contrato, :numero, :tipo, :competencia, :descricao, :valor, :vencimento, :status,
                    :forma, :gateway, :externo, :link, :enviada, :erro, :recebida, :recebido, :tarifa, :motivo,
                    :emissao, :baixa, :baixado, :criadoEm, :criadoPor, :em, :por, 0)
                """ : """
                update financeiro.cobranca set status = :status, gateway = :gateway, id_externo = :externo,
                    link_pagamento = :link, enviada_em = :enviada, erro_envio = :erro, recebida_em = :recebida,
                    valor_recebido = :recebido, tarifa = :tarifa, motivo_cancelamento = :motivo,
                    lancamento_emissao_id = :emissao, lancamento_baixa_id = :baixa, valor_baixado = :baixado,
                    atualizado_em = :em,
                    atualizado_por = :por, versao = versao + 1
                 where id = :id and versao = :versao
                """;
        int linhas = jdbc.sql(sql).param("id", c.id()).param("empresa", c.empresaId()).param("contrato", c.contratoId())
                .param("numero", c.contratoNumero()).param("tipo", c.tipo().name())
                .param("competencia", data(c.competencia())).param("descricao", c.descricao()).param("valor", c.valor())
                .param("vencimento", data(c.vencimento())).param("status", c.status().name())
                .param("forma", c.forma().name()).param("gateway", c.gateway().name()).param("externo", c.idExterno())
                .param("link", c.linkPagamento()).param("enviada", ts(c.enviadaEm())).param("erro", c.erroEnvio())
                .param("recebida", data(c.recebidaEm())).param("recebido", c.valorRecebido())
                .param("tarifa", c.tarifa()).param("motivo", c.motivoCancelamento())
                .param("emissao", c.lancamentoEmissaoId()).param("baixa", c.lancamentoBaixaId())
                .param("baixado", c.valorBaixado())
                .param("criadoEm", ts(c.criadoEm())).param("criadoPor", c.criadoPor())
                .param("em", ts(c.atualizadoEm())).param("por", c.atualizadoPor()).param("versao", c.versao())
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Cobrança", c.id());
        }
        return buscar(c.id()).orElseThrow();
    }

    @Override
    public Optional<Cobranca> buscar(UUID id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query((rs, i) -> cobranca(rs)).optional();
    }

    @Override
    public List<Cobranca> listar(Filtro f) {
        return jdbc.sql(SELECT + """
                 where (cast(:status as varchar) is null or status = :status)
                   and (cast(:empresa as uuid) is null or empresa_id = :empresa)
                   and (cast(:de as date) is null or vencimento >= :de)
                   and (cast(:ate as date) is null or vencimento <= :ate)
                 order by vencimento desc, criado_em desc
                 limit :limite
                """).param("status", f.status() == null ? null : f.status().name()).param("empresa", f.empresaId())
                .param("de", data(f.de())).param("ate", data(f.ate())).param("limite", f.limite())
                .query((rs, i) -> cobranca(rs)).list();
    }

    @Override
    public List<Cobranca> emAberto() {
        return jdbc.sql(SELECT + " where status in ('PENDENTE', 'VENCIDA') order by vencimento")
                .query((rs, i) -> cobranca(rs)).list();
    }

    @Override
    public Optional<Cobranca> porIdExterno(Gateway gateway, String idExterno) {
        return jdbc.sql(SELECT + " where gateway = :g and id_externo = :e").param("g", gateway.name())
                .param("e", idExterno).query((rs, i) -> cobranca(rs)).optional();
    }

    @Override
    public boolean existe(UUID contratoId, TipoDeCobranca tipo, LocalDate competencia) {
        return jdbc.sql("""
                select exists (select 1 from financeiro.cobranca
                                where contrato_id = :c and tipo = :t and competencia = :m)
                """).param("c", contratoId).param("t", tipo.name()).param("m", data(competencia))
                .query(Boolean.class).single();
    }

    @Override
    public boolean implantacaoGerada(UUID contratoId) {
        return jdbc.sql("""
                select exists (select 1 from financeiro.cobranca where contrato_id = :c and tipo = 'IMPLANTACAO')
                """).param("c", contratoId).query(Boolean.class).single();
    }

    @Override
    public Optional<String> clienteNoGateway(UUID empresaId, Gateway gateway) {
        return jdbc.sql("select id_externo from financeiro.cliente_gateway where empresa_id = :e and gateway = :g")
                .param("e", empresaId).param("g", gateway.name()).query(String.class).optional();
    }

    @Override
    public void guardarClienteNoGateway(UUID empresaId, Gateway gateway, String idExterno) {
        jdbc.sql("""
                insert into financeiro.cliente_gateway (empresa_id, gateway, id_externo) values (:e, :g, :x)
                on conflict (empresa_id, gateway) do update set id_externo = excluded.id_externo
                """).param("e", empresaId).param("g", gateway.name()).param("x", idExterno).update();
    }

    private static Cobranca cobranca(ResultSet rs) throws SQLException {
        return new Cobranca(uuid(rs, "id"), uuid(rs, "empresa_id"), uuid(rs, "contrato_id"),
                rs.getString("contrato_numero"), enumeracao(TipoDeCobranca.class, rs, "tipo"), data(rs, "competencia"),
                rs.getString("descricao"), rs.getBigDecimal("valor"), data(rs, "vencimento"),
                enumeracao(StatusDaCobranca.class, rs, "status"), enumeracao(FormaDePagamento.class, rs, "forma_pagamento"),
                enumeracao(Gateway.class, rs, "gateway"), rs.getString("id_externo"), rs.getString("link_pagamento"),
                instante(rs, "enviada_em"), rs.getString("erro_envio"), data(rs, "recebida_em"),
                rs.getBigDecimal("valor_recebido"), rs.getBigDecimal("tarifa"), rs.getString("motivo_cancelamento"),
                uuid(rs, "lancamento_emissao_id"), uuid(rs, "lancamento_baixa_id"), rs.getBigDecimal("valor_baixado"),
                instante(rs, "criado_em"),
                rs.getString("criado_por"), instante(rs, "atualizado_em"), rs.getString("atualizado_por"),
                rs.getLong("versao"));
    }
}

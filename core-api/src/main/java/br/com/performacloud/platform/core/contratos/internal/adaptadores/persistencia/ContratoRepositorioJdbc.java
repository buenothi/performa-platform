package br.com.performacloud.platform.core.contratos.internal.adaptadores.persistencia;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.contratos.internal.dominio.CondicoesDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.ContratoRepositorio;
import br.com.performacloud.platform.core.contratos.internal.dominio.DocumentoDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.IndiceReajuste;
import br.com.performacloud.platform.core.contratos.internal.dominio.ItemDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.MudancaDeStatus;
import br.com.performacloud.platform.core.contratos.internal.dominio.StatusContrato;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador JDBC da porta {@link ContratoRepositorio}. O contrato é gravado com itens, variáveis, documento atual e
 * linha do tempo; o Row Level Security do Postgres faz o isolamento por empresa.
 */
@Repository
class ContratoRepositorioJdbc implements ContratoRepositorio {

    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final JsonMapper json;

    ContratoRepositorioJdbc(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<Contrato> listar(UUID empresaId, StatusContrato status, int limite) {
        return carregar(jdbc.sql("""
                        select * from contratos.contrato
                         where (cast(:empresa as uuid) is null or empresa_id = cast(:empresa as uuid))
                           and (cast(:status as varchar) is null or status = cast(:status as varchar))
                         order by criado_em desc
                         limit :limite
                        """)
                .param("empresa", empresaId)
                .param("status", status == null ? null : status.name())
                .param("limite", limite)
                .query(this::linha).list());
    }

    @Override
    public Optional<Contrato> buscar(UUID empresaId, UUID contratoId) {
        return carregar(jdbc.sql("select * from contratos.contrato where id = :id and empresa_id = :empresa")
                .param("id", contratoId).param("empresa", empresaId)
                .query(this::linha).list()).stream().findFirst();
    }

    @Override
    public List<Contrato> assinadosComVigenciaAte(LocalDate hoje) {
        return carregar(jdbc.sql("""
                        select * from contratos.contrato
                         where status = 'ASSINADO' and vigencia_inicio <= :hoje
                         order by vigencia_inicio
                        """)
                .param("hoje", Date.valueOf(hoje))
                .query(this::linha).list());
    }

    @Override
    public String proximoNumero(int ano) {
        long seq = jdbc.sql("select nextval('contratos.numero_contrato')").query(Long.class).single();
        return "PC-%d-%04d".formatted(ano, seq);
    }

    @Override
    public Contrato salvar(Contrato c) {
        boolean existe = jdbc.sql("select count(*) from contratos.contrato where id = :id").param("id", c.id())
                .query(Long.class).single() > 0;
        if (!existe) {
            inserir(c);
        } else {
            if (c.documento() != null) {
                gravarDocumento(c);
            }
            atualizar(c);
        }
        gravarItens(c);
        gravarVariaveis(c);
        gravarHistorico(c);
        return buscar(c.empresaId(), c.id()).orElseThrow();
    }

    private void inserir(Contrato c) {
        jdbc.sql("""
                        insert into contratos.contrato
                            (id, tenant_id, empresa_id, numero, status, modelo_versao_id, signatario_id, vigencia_inicio,
                             vigencia_meses, renovacao_automatica, indice_reajuste, aviso_previo_dias, fidelidade_meses,
                             valor_mensal_total, valor_implantacao_total, documento_id, ativado_em,
                             criado_em, criado_por, atualizado_em, atualizado_por, versao)
                        values (:id, :empresa, :empresa, :numero, :status, :modeloVersao, :signatario, :inicio,
                                :meses, :renovacao, :indice, :aviso, :fidelidade, :mensal, :implantacao, null, null,
                                :criadoEm, :criadoPor, :atualizadoEm, :atualizadoPor, 0)
                        """)
                .param("id", c.id())
                .param("empresa", c.empresaId())
                .param("numero", c.numero())
                .param("criadoEm", Timestamp.from(c.criadoEm()))
                .param("criadoPor", c.criadoPor())
                .params(campos(c))
                .update();
    }

    private void atualizar(Contrato c) {
        int linhas = jdbc.sql("""
                        update contratos.contrato
                           set status = :status, modelo_versao_id = :modeloVersao, signatario_id = :signatario,
                               vigencia_inicio = :inicio, vigencia_meses = :meses, renovacao_automatica = :renovacao,
                               indice_reajuste = :indice, aviso_previo_dias = :aviso, fidelidade_meses = :fidelidade,
                               valor_mensal_total = :mensal, valor_implantacao_total = :implantacao,
                               documento_id = :documento, ativado_em = :ativadoEm,
                               atualizado_em = :atualizadoEm, atualizado_por = :atualizadoPor, versao = versao + 1
                         where id = :id and versao = :versao
                        """)
                .param("id", c.id())
                .param("versao", c.versao())
                .param("documento", c.documento() == null ? null : c.documento().id())
                .param("ativadoEm", c.ativadoEm() == null ? null : Timestamp.from(c.ativadoEm()))
                .params(campos(c))
                .update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Contrato", c.id());
        }
    }

    private static Map<String, Object> campos(Contrato c) {
        CondicoesDoContrato k = c.condicoes();
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("status", c.status().name());
        p.put("modeloVersao", c.modeloVersaoId());
        p.put("signatario", c.signatarioId());
        p.put("inicio", k.vigenciaInicio() == null ? null : Date.valueOf(k.vigenciaInicio()));
        p.put("meses", k.vigenciaMeses());
        p.put("renovacao", k.renovacaoAutomatica());
        p.put("indice", k.indiceReajuste().name());
        p.put("aviso", k.avisoPrevioDias());
        p.put("fidelidade", k.fidelidadeMeses());
        p.put("mensal", c.valorMensalTotal());
        p.put("implantacao", c.valorImplantacaoTotal());
        p.put("atualizadoEm", Timestamp.from(c.atualizadoEm()));
        p.put("atualizadoPor", c.atualizadoPor());
        return p;
    }

    /** Documento é imutável; só o aceite chega depois. */
    private void gravarDocumento(Contrato c) {
        DocumentoDoContrato d = c.documento();
        DocumentoDoContrato.Aceite a = d.aceite();
        jdbc.sql("""
                        insert into contratos.documento
                            (id, tenant_id, contrato_id, modelo_versao_id, variaveis, hash_sha256, chave_arquivo, tamanho,
                             gerado_em, gerado_por, provedor_assinatura,
                             aceito_por, aceito_em, aceite_ip, aceite_user_agent, hash_confirmado)
                        values (:id, :empresa, :contrato, :modeloVersao, :variaveis, :hash, :chave, :tamanho,
                                :geradoEm, :geradoPor, :provedor, :aceitoPor, :aceitoEm, :ip, :ua, :hashConfirmado)
                        on conflict (id) do update
                           set aceito_por = excluded.aceito_por, aceito_em = excluded.aceito_em,
                               aceite_ip = excluded.aceite_ip, aceite_user_agent = excluded.aceite_user_agent,
                               hash_confirmado = excluded.hash_confirmado
                         where contratos.documento.aceito_em is null
                        """)
                .param("id", d.id())
                .param("empresa", c.empresaId())
                .param("contrato", c.id())
                .param("modeloVersao", d.modeloVersaoId())
                .param("variaveis", json.writeValueAsString(d.variaveis()))
                .param("hash", d.hashSha256())
                .param("chave", d.chaveDoArquivo())
                .param("tamanho", d.tamanho())
                .param("geradoEm", Timestamp.from(d.geradoEm()))
                .param("geradoPor", d.geradoPor())
                .param("provedor", d.provedorAssinatura())
                .param("aceitoPor", a == null ? null : a.usuarioId())
                .param("aceitoEm", a == null ? null : Timestamp.from(a.em()))
                .param("ip", a == null ? null : a.ip())
                .param("ua", a == null ? null : a.userAgent())
                .param("hashConfirmado", a == null ? null : a.hashConfirmado())
                .update();
    }

    private void gravarItens(Contrato c) {
        jdbc.sql("delete from contratos.item_contrato where contrato_id = :id").param("id", c.id()).update();
        int ordem = 0;
        for (ItemDoContrato i : c.itens()) {
            jdbc.sql("""
                            insert into contratos.item_contrato
                                (contrato_id, ordem, tenant_id, descricao, quantidade, valor_unitario, valor_implantacao)
                            values (:id, :ordem, :empresa, :descricao, :quantidade, :unitario, :implantacao)
                            """)
                    .param("id", c.id())
                    .param("ordem", ordem++)
                    .param("empresa", c.empresaId())
                    .param("descricao", i.descricao())
                    .param("quantidade", i.quantidade())
                    .param("unitario", i.valorUnitario())
                    .param("implantacao", i.valorImplantacao())
                    .update();
        }
    }

    private void gravarVariaveis(Contrato c) {
        jdbc.sql("delete from contratos.contrato_variavel where contrato_id = :id").param("id", c.id()).update();
        c.variaveisManuais().forEach((nome, valor) -> jdbc.sql("""
                        insert into contratos.contrato_variavel (contrato_id, nome, tenant_id, valor)
                        values (:id, :nome, :empresa, :valor)
                        """)
                .param("id", c.id()).param("nome", nome).param("empresa", c.empresaId()).param("valor", valor)
                .update());
    }

    /** Linha do tempo só cresce: grava o que ainda não está no banco. */
    private void gravarHistorico(Contrato c) {
        int gravadas = jdbc.sql("select count(*) from contratos.historico_status where contrato_id = :id")
                .param("id", c.id()).query(Integer.class).single();
        List<MudancaDeStatus> todas = c.historico();
        for (int i = gravadas; i < todas.size(); i++) {
            MudancaDeStatus m = todas.get(i);
            jdbc.sql("""
                            insert into contratos.historico_status
                                (contrato_id, ordem, tenant_id, de, para, motivo, ator_id, ator_tipo, em)
                            values (:id, :ordem, :empresa, :de, :para, :motivo, :ator, :atorTipo, :em)
                            """)
                    .param("id", c.id())
                    .param("ordem", i)
                    .param("empresa", c.empresaId())
                    .param("de", m.de() == null ? null : m.de().name())
                    .param("para", m.para().name())
                    .param("motivo", m.motivo())
                    .param("ator", m.ator())
                    .param("atorTipo", m.atorTipo())
                    .param("em", Timestamp.from(m.em()))
                    .update();
        }
    }

    private List<Contrato> carregar(List<Linha> linhas) {
        if (linhas.isEmpty()) {
            return List.of();
        }
        UUID[] ids = linhas.stream().map(Linha::id).toArray(UUID[]::new);
        Map<UUID, List<ItemDoContrato>> itens = new LinkedHashMap<>();
        Map<UUID, Map<String, String>> variaveis = new LinkedHashMap<>();
        Map<UUID, List<MudancaDeStatus>> historico = new LinkedHashMap<>();
        for (UUID id : ids) {
            itens.put(id, new ArrayList<>());
            variaveis.put(id, new LinkedHashMap<>());
            historico.put(id, new ArrayList<>());
        }
        jdbc.sql("select * from contratos.item_contrato where contrato_id = any(:ids) order by contrato_id, ordem")
                .param("ids", ids)
                .query((rs, n) -> {
                    itens.get(rs.getObject("contrato_id", UUID.class)).add(new ItemDoContrato(
                            rs.getString("descricao"), rs.getInt("quantidade"), rs.getBigDecimal("valor_unitario"),
                            rs.getBigDecimal("valor_implantacao")));
                    return null;
                }).list();
        jdbc.sql("select * from contratos.contrato_variavel where contrato_id = any(:ids) order by nome")
                .param("ids", ids)
                .query((rs, n) -> variaveis.get(rs.getObject("contrato_id", UUID.class))
                        .put(rs.getString("nome"), rs.getString("valor")))
                .list();
        jdbc.sql("select * from contratos.historico_status where contrato_id = any(:ids) order by contrato_id, ordem")
                .param("ids", ids)
                .query((rs, n) -> {
                    historico.get(rs.getObject("contrato_id", UUID.class)).add(new MudancaDeStatus(
                            status(rs.getString("de")), status(rs.getString("para")), rs.getString("motivo"),
                            rs.getString("ator_id"), rs.getString("ator_tipo"), rs.getTimestamp("em").toInstant()));
                    return null;
                }).list();
        UUID[] documentos = linhas.stream().map(Linha::documentoId).filter(d -> d != null).toArray(UUID[]::new);
        Map<UUID, DocumentoDoContrato> docs = new LinkedHashMap<>();
        if (documentos.length > 0) {
            jdbc.sql("select * from contratos.documento where id = any(:ids)")
                    .param("ids", documentos)
                    .query(this::documento).list()
                    .forEach(d -> docs.put(d.id(), d));
        }
        return linhas.stream().map(l -> Contrato.reconstituir(l.id(), l.empresaId(), l.numero(), l.status(),
                        l.modeloVersaoId(), l.signatarioId(), l.condicoes(), itens.get(l.id()), variaveis.get(l.id()),
                        l.documentoId() == null ? null : docs.get(l.documentoId()), l.ativadoEm(),
                        historico.get(l.id()), l.criadoEm(), l.criadoPor(), l.atualizadoEm(), l.atualizadoPor(),
                        l.versao()))
                .toList();
    }

    private DocumentoDoContrato documento(ResultSet rs, int n) throws SQLException {
        Timestamp aceitoEm = rs.getTimestamp("aceito_em");
        DocumentoDoContrato.Aceite aceite = aceitoEm == null ? null : new DocumentoDoContrato.Aceite(
                rs.getString("aceito_por"), aceitoEm.toInstant(), rs.getString("aceite_ip"),
                rs.getString("aceite_user_agent"), rs.getString("hash_confirmado"));
        return new DocumentoDoContrato(rs.getObject("id", UUID.class), rs.getObject("modelo_versao_id", UUID.class),
                json.readValue(rs.getString("variaveis"), MAPA), rs.getString("hash_sha256"),
                rs.getString("chave_arquivo"), rs.getLong("tamanho"), rs.getTimestamp("gerado_em").toInstant(),
                rs.getString("gerado_por"), rs.getString("provedor_assinatura"), aceite);
    }

    private Linha linha(ResultSet rs, int n) throws SQLException {
        Date inicio = rs.getDate("vigencia_inicio");
        Integer fidelidade = rs.getObject("fidelidade_meses", Integer.class);
        Timestamp ativado = rs.getTimestamp("ativado_em");
        return new Linha(rs.getObject("id", UUID.class), rs.getObject("empresa_id", UUID.class),
                rs.getString("numero"), StatusContrato.valueOf(rs.getString("status")),
                rs.getObject("modelo_versao_id", UUID.class), rs.getObject("signatario_id", UUID.class),
                new CondicoesDoContrato(inicio == null ? null : inicio.toLocalDate(), rs.getInt("vigencia_meses"),
                        rs.getBoolean("renovacao_automatica"), IndiceReajuste.valueOf(rs.getString("indice_reajuste")),
                        rs.getInt("aviso_previo_dias"), fidelidade),
                rs.getObject("documento_id", UUID.class), ativado == null ? null : ativado.toInstant(),
                rs.getTimestamp("criado_em").toInstant(), rs.getString("criado_por"),
                rs.getTimestamp("atualizado_em").toInstant(), rs.getString("atualizado_por"), rs.getLong("versao"));
    }

    private static StatusContrato status(String s) {
        return s == null ? null : StatusContrato.valueOf(s);
    }

    private record Linha(UUID id, UUID empresaId, String numero, StatusContrato status, UUID modeloVersaoId,
                         UUID signatarioId, CondicoesDoContrato condicoes, UUID documentoId, Instant ativadoEm,
                         Instant criadoEm, String criadoPor, Instant atualizadoEm, String atualizadoPor,
                         long versao) {
    }
}

package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.data;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.ts;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse.MomentoDaNota;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfseRepositorio;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

@Repository
class ConfiguracaoNfseJdbc implements ConfiguracaoNfseRepositorio {

    private static final UUID ID = new UUID(0, 2);

    private final JdbcClient jdbc;

    ConfiguracaoNfseJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ConfiguracaoNfse carregar() {
        return jdbc.sql("""
                select ativa, emitir_quando, emitir_desde, servico_municipal_id, servico_municipal_codigo,
                       servico_municipal_nome, descricao_servico, observacoes, iss, pis, cofins, csll, ir, inss,
                       nbs_codigo, situacao_tributaria, classificacao_tributaria, indicador_operacao,
                       provisionar_tributos, aliquota_provisao, atualizado_em, atualizado_por, versao
                  from financeiro.configuracao_nfse where id = 1
                """).query((rs, i) -> new ConfiguracaoNfse(rs.getBoolean("ativa"),
                        MomentoDaNota.valueOf(rs.getString("emitir_quando")), data(rs, "emitir_desde"),
                        rs.getString("servico_municipal_id"), rs.getString("servico_municipal_codigo"),
                        rs.getString("servico_municipal_nome"), rs.getString("descricao_servico"),
                        rs.getString("observacoes"), rs.getBigDecimal("iss"), rs.getBigDecimal("pis"),
                        rs.getBigDecimal("cofins"), rs.getBigDecimal("csll"), rs.getBigDecimal("ir"),
                        rs.getBigDecimal("inss"), rs.getString("nbs_codigo"), rs.getString("situacao_tributaria"),
                        rs.getString("classificacao_tributaria"), rs.getString("indicador_operacao"),
                        rs.getBoolean("provisionar_tributos"), rs.getBigDecimal("aliquota_provisao"),
                        instante(rs, "atualizado_em"), rs.getString("atualizado_por"), rs.getLong("versao")))
                .single();
    }

    @Override
    public ConfiguracaoNfse salvar(ConfiguracaoNfse c, String autor) {
        int linhas = jdbc.sql("""
                update financeiro.configuracao_nfse set ativa = :ativa, emitir_quando = :quando, emitir_desde = :desde,
                    servico_municipal_id = :sid, servico_municipal_codigo = :scod, servico_municipal_nome = :snome,
                    descricao_servico = :descricao, observacoes = :obs, iss = :iss, pis = :pis, cofins = :cofins,
                    csll = :csll, ir = :ir, inss = :inss, nbs_codigo = :nbs, situacao_tributaria = :situacao,
                    classificacao_tributaria = :classificacao, indicador_operacao = :indicador,
                    provisionar_tributos = :provisionar, aliquota_provisao = :aliquota, atualizado_em = now(),
                    atualizado_por = :por, versao = versao + 1
                 where id = 1 and versao = :versao
                """).param("ativa", c.ativa()).param("quando", c.emitirQuando().name())
                .param("desde", data(c.emitirDesde())).param("sid", c.servicoMunicipalId())
                .param("scod", c.servicoMunicipalCodigo()).param("snome", c.servicoMunicipalNome())
                .param("descricao", c.descricaoServico()).param("obs", c.observacoes()).param("iss", c.iss())
                .param("pis", c.pis()).param("cofins", c.cofins()).param("csll", c.csll()).param("ir", c.ir())
                .param("inss", c.inss()).param("nbs", c.nbsCodigo()).param("situacao", c.situacaoTributaria())
                .param("classificacao", c.classificacaoTributaria()).param("indicador", c.indicadorOperacao())
                .param("provisionar", c.provisionarTributos()).param("aliquota", c.aliquotaProvisao())
                .param("por", autor).param("versao", c.versao()).update();
        if (linhas == 0) {
            throw new VersaoDesatualizadaException("Configuração da NFS-e", ID);
        }
        return carregar();
    }
}

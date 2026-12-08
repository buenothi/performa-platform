package br.com.performacloud.platform.core.contratos.internal.aplicacao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import br.com.performacloud.platform.core.clientes.FichaDaEmpresa;
import br.com.performacloud.platform.core.contatos.ResumoDoContato;
import br.com.performacloud.platform.core.contratos.internal.dominio.CatalogoDeVariaveis;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.ItemDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.Variavel;

/**
 * Junta cadastro, signatário, contrato e Performa no mapa que o modelo lê, com as mesmas chaves do
 * {@link CatalogoDeVariaveis}. Esse mapa é também o retrato guardado com o documento.
 */
final class MontagemDasVariaveis {

    private MontagemDasVariaveis() {
    }

    static Map<String, Object> montar(Contrato c, FichaDaEmpresa empresa, ResumoDoContato signatario,
                                      Contratada performa, LocalDate hoje) {
        Map<String, Object> d = new LinkedHashMap<>();
        CatalogoDeVariaveis.colocar(d, "empresa.razao_social", empresa.razaoSocial());
        CatalogoDeVariaveis.colocar(d, "empresa.nome_fantasia", empresa.nomeFantasia());
        CatalogoDeVariaveis.colocar(d, "empresa.documento", empresa.documento());
        CatalogoDeVariaveis.colocar(d, "empresa.tipo_pessoa", empresa.tipoPessoa());
        CatalogoDeVariaveis.colocar(d, "empresa.inscricao_estadual", empresa.inscricaoEstadual());
        CatalogoDeVariaveis.colocar(d, "empresa.inscricao_municipal", empresa.inscricaoMunicipal());
        FichaDaEmpresa.Endereco sede = empresa.sede();
        if (sede != null) {
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.completo", sede.completo());
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.logradouro", sede.logradouro());
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.numero", sede.numero());
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.complemento", sede.complemento());
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.bairro", sede.bairro());
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.municipio", sede.municipio());
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.uf", sede.uf());
            CatalogoDeVariaveis.colocar(d, "empresa.endereco.cep", sede.cep());
        }
        if (signatario != null) {
            CatalogoDeVariaveis.colocar(d, "signatario.nome", signatario.nome());
            CatalogoDeVariaveis.colocar(d, "signatario.cpf", signatario.cpf());
            CatalogoDeVariaveis.colocar(d, "signatario.email", signatario.email());
            CatalogoDeVariaveis.colocar(d, "signatario.cargo", signatario.cargo());
        }
        var cond = c.condicoes();
        CatalogoDeVariaveis.colocar(d, "contrato.numero", c.numero());
        CatalogoDeVariaveis.colocar(d, "contrato.vigencia_inicio", cond.vigenciaInicio());
        CatalogoDeVariaveis.colocar(d, "contrato.vigencia_fim", cond.vigenciaFim());
        CatalogoDeVariaveis.colocar(d, "contrato.vigencia_meses", cond.vigenciaMeses());
        CatalogoDeVariaveis.colocar(d, "contrato.renovacao_automatica", cond.renovacaoAutomatica());
        CatalogoDeVariaveis.colocar(d, "contrato.indice_reajuste", cond.indiceReajuste().rotulo());
        CatalogoDeVariaveis.colocar(d, "contrato.aviso_previo_dias", cond.avisoPrevioDias());
        CatalogoDeVariaveis.colocar(d, "contrato.fidelidade_meses", cond.fidelidadeMeses());
        CatalogoDeVariaveis.colocar(d, "contrato.valor_mensal_total", c.valorMensalTotal());
        CatalogoDeVariaveis.colocar(d, "contrato.valor_implantacao_total", c.valorImplantacaoTotal());
        List<Map<String, Object>> itens = new ArrayList<>();
        for (ItemDoContrato i : c.itens()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("descricao", i.descricao());
            item.put("quantidade", i.quantidade());
            item.put("valor_unitario", i.valorUnitario());
            item.put("valor_mensal", i.valorMensal());
            item.put("valor_implantacao", i.valorImplantacao());
            itens.add(item);
        }
        d.put(CatalogoDeVariaveis.LISTA_DE_ITENS, itens);
        CatalogoDeVariaveis.colocar(d, "performa.razao_social", performa.razaoSocial());
        CatalogoDeVariaveis.colocar(d, "performa.documento", performa.documento());
        CatalogoDeVariaveis.colocar(d, "performa.endereco", performa.endereco());
        d.put("hoje", hoje);
        c.variaveisManuais().forEach((k, v) -> CatalogoDeVariaveis.colocar(d, CatalogoDeVariaveis.PREFIXO_MANUAL + k, v));
        return d;
    }

    /** Variáveis obrigatórias que o modelo usa e ficaram sem valor. */
    static List<String> faltando(List<String> referencias, Map<String, Object> dados) {
        List<String> p = new ArrayList<>();
        for (String r : referencias) {
            Variavel v = CatalogoDeVariaveis.buscar(r).orElse(null);
            if (v == null || !v.obrigatoria()) {
                continue;
            }
            Object valor = CatalogoDeVariaveis.ler(dados, r);
            if (valor == null || valor.toString().isBlank()) {
                p.add("Sem valor: " + v.descricao() + " ({{" + r + "}})");
            }
        }
        return p;
    }
}

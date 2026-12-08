package br.com.performacloud.platform.core.clientes.internal.adaptadores.persistencia;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.clientes.internal.dominio.Empresa;
import br.com.performacloud.platform.core.clientes.internal.dominio.EmpresaRepositorio;
import br.com.performacloud.platform.core.clientes.internal.dominio.Estagio;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Adaptador JPA da porta {@link EmpresaRepositorio}: traduz entre o domínio e as tabelas. */
@Repository
class EmpresaRepositorioJpa implements EmpresaRepositorio {

    private final EmpresaJpaRepository jpa;

    EmpresaRepositorioJpa(EmpresaJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Empresa> buscar(UUID id) {
        return jpa.findById(id).map(EmpresaEntity::paraDominio);
    }

    @Override
    public boolean existe(UUID id) {
        return jpa.existsById(id);
    }

    @Override
    public boolean existeDocumento(String documento) {
        return jpa.existsByDocumento(documento);
    }

    @Override
    public Map<UUID, String> razoesSociais(Collection<UUID> ids) {
        Map<UUID, String> nomes = new HashMap<>();
        if (!ids.isEmpty()) {
            jpa.razoesSociais(ids).forEach(linha -> nomes.put((UUID) linha[0], (String) linha[1]));
        }
        return nomes;
    }

    @Override
    public List<Empresa> listar(Estagio estagio, String termo, String prefixoDocumento, int limite) {
        PageRequest pagina = PageRequest.of(0, limite);
        List<EmpresaEntity> linhas;
        if (termo == null) {
            linhas = estagio == null
                    ? jpa.findAllByOrderByRazaoSocial(pagina)
                    : jpa.findByEstagioOrderByRazaoSocial(estagio, pagina);
        } else {
            linhas = jpa.buscar(estagio, "%" + termo + "%", prefixoDocumento == null ? null : prefixoDocumento + "%",
                    pagina);
        }
        return linhas.stream().map(EmpresaEntity::paraDominio).toList();
    }

    @Override
    public Empresa salvar(Empresa empresa) {
        EmpresaEntity linha = jpa.findById(empresa.id()).orElse(null);
        try {
            if (linha == null) {
                linha = EmpresaEntity.nova(empresa);
            } else {
                if (linha.versao() != empresa.versao()) {
                    throw new VersaoDesatualizadaException("Empresa", empresa.id());
                }
                linha.copiar(empresa);
            }
            // Flush para a versão nova (e o ETag da resposta) já sair daqui.
            return jpa.saveAndFlush(linha).paraDominio();
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new VersaoDesatualizadaException("Empresa", empresa.id());
        }
    }
}

package br.com.performacloud.platform.core.contatos.internal.adaptadores.persistencia;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.contatos.internal.dominio.Contato;
import br.com.performacloud.platform.core.contatos.internal.dominio.ContatoRepositorio;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Adaptador JPA da porta {@link ContatoRepositorio}. */
@Repository
class ContatoRepositorioJpa implements ContatoRepositorio {

    private final ContatoJpaRepository jpa;

    ContatoRepositorioJpa(ContatoJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Contato> listarAtivos(UUID empresaId) {
        return jpa.findByEmpresaIdAndExcluidoEmIsNullOrderByNome(empresaId).stream()
                .map(ContatoEntity::paraDominio).toList();
    }

    @Override
    public Optional<Contato> buscarAtivo(UUID empresaId, UUID contatoId) {
        return jpa.findByIdAndEmpresaIdAndExcluidoEmIsNull(contatoId, empresaId).map(ContatoEntity::paraDominio);
    }

    @Override
    public Contato salvar(Contato contato) {
        ContatoEntity linha = jpa.findById(contato.id()).orElse(null);
        try {
            if (linha == null) {
                linha = ContatoEntity.novo(contato);
            } else {
                if (linha.versao() != contato.versao()) {
                    throw new VersaoDesatualizadaException("Contato", contato.id());
                }
                linha.copiar(contato);
            }
            return jpa.saveAndFlush(linha).paraDominio();
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new VersaoDesatualizadaException("Contato", contato.id());
        }
    }
}

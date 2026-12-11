package br.com.performacloud.platform.core.contatos.internal.adaptadores.persistencia;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** O Row Level Security garante o tenant; aqui só se filtra pela empresa. */
interface ContatoJpaRepository extends JpaRepository<ContatoEntity, UUID> {

    List<ContatoEntity> findByEmpresaIdAndExcluidoEmIsNullOrderByNome(UUID empresaId);

    Optional<ContatoEntity> findByIdAndEmpresaIdAndExcluidoEmIsNull(UUID id, UUID empresaId);

    /** Pares (empresa, papéis) dos contatos ativos: só o que o painel precisa, sem carregar dados pessoais. */
    @Query("select c.empresaId, c.papeis from ContatoEntity c where c.excluidoEm is null")
    List<Object[]> papeisDosAtivos();
}

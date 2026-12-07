package br.com.performacloud.platform.core.contatos.internal.adaptadores.persistencia;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** O Row Level Security garante o tenant; aqui só se filtra pela empresa. */
interface ContatoJpaRepository extends JpaRepository<ContatoEntity, UUID> {

    List<ContatoEntity> findByEmpresaIdAndExcluidoEmIsNullOrderByNome(UUID empresaId);

    Optional<ContatoEntity> findByIdAndEmpresaIdAndExcluidoEmIsNull(UUID id, UUID empresaId);
}

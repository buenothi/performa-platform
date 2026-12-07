package br.com.performacloud.platform.core.contatos.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** O Row Level Security garante o tenant; aqui só se filtra pela empresa. */
interface ContatoRepository extends JpaRepository<Contato, UUID> {

    List<Contato> findByEmpresaIdAndExcluidoEmIsNullOrderByNome(UUID empresaId);

    Optional<Contato> findByIdAndEmpresaIdAndExcluidoEmIsNull(UUID id, UUID empresaId);
}

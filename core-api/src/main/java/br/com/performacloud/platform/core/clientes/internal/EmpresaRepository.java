package br.com.performacloud.platform.core.clientes.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Sem filtro de tenant aqui de propósito: o Row Level Security do Postgres faz o isolamento. */
interface EmpresaRepository extends JpaRepository<Empresa, UUID> {

    boolean existsByDocumento(String documento);

    List<Empresa> findByEstagioOrderByRazaoSocial(Estagio estagio, Pageable pageable);

    List<Empresa> findAllByOrderByRazaoSocial(Pageable pageable);
}

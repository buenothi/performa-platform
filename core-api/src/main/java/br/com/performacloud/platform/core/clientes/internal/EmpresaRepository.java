package br.com.performacloud.platform.core.clientes.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Sem filtro de tenant aqui de propósito: o Row Level Security do Postgres faz o isolamento. */
interface EmpresaRepository extends JpaRepository<Empresa, UUID> {

    boolean existsByDocumento(String documento);

    List<Empresa> findByEstagioOrderByRazaoSocial(Estagio estagio, Pageable pageable);

    List<Empresa> findAllByOrderByRazaoSocial(Pageable pageable);

    /** Busca por razão social, nome fantasia ou início do documento. */
    @Query("""
            select e from Empresa e
            where (:estagio is null or e.estagio = :estagio)
              and (lower(e.razaoSocial) like :termo
                   or lower(coalesce(e.nomeFantasia, '')) like :termo
                   or (:documento is not null and e.documento like :documento))
            order by e.razaoSocial
            """)
    List<Empresa> buscar(@Param("estagio") Estagio estagio, @Param("termo") String termo,
                         @Param("documento") String documento, Pageable pageable);
}

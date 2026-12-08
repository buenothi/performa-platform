package br.com.performacloud.platform.core.clientes.internal.adaptadores.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.performacloud.platform.core.clientes.internal.dominio.Estagio;

/** Sem filtro de tenant aqui de propósito: o Row Level Security do Postgres faz o isolamento. */
interface EmpresaJpaRepository extends JpaRepository<EmpresaEntity, UUID> {

    boolean existsByDocumento(String documento);

    @Query("select e.id, e.razaoSocial from EmpresaEntity e where e.id in :ids")
    List<Object[]> razoesSociais(@Param("ids") Collection<UUID> ids);

    List<EmpresaEntity> findByEstagioOrderByRazaoSocial(Estagio estagio, Pageable pageable);

    List<EmpresaEntity> findAllByOrderByRazaoSocial(Pageable pageable);

    /** Busca por razão social, nome fantasia ou início do documento. */
    @Query("""
            select e from EmpresaEntity e
            where (:estagio is null or e.estagio = :estagio)
              and (lower(e.razaoSocial) like :termo
                   or lower(coalesce(e.nomeFantasia, '')) like :termo
                   or (:documento is not null and e.documento like :documento))
            order by e.razaoSocial
            """)
    List<EmpresaEntity> buscar(@Param("estagio") Estagio estagio, @Param("termo") String termo,
                               @Param("documento") String documento, Pageable pageable);
}

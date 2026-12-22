package br.com.estoque.repository;

import br.com.estoque.domain.Alerta;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AlertaRepository extends JpaRepository<Alerta, Long>, JpaSpecificationExecutor<Alerta> {

    @Override
    @EntityGraph(attributePaths = "produto")
    Page<Alerta> findAll(Specification<Alerta> spec, Pageable pageable);

    @EntityGraph(attributePaths = "produto")
    Optional<Alerta> findWithProdutoById(Long id);

    Optional<Alerta> findByProdutoId(Long produtoId);

    /** Abertos, ligados e não descartados pelo usuário: os mais importantes e recentes primeiro. */
    @Query("""
            select a from Alerta a join fetch a.produto
            where a.encerradoEm is null and a.ativo = true
              and not exists (select 1 from AlertaUsuario u
                              where u.alertaId = a.id and u.usuarioId = :usuarioId and u.descartadoEm is not null)
            order by a.importancia desc, a.criadoEm desc, a.id desc""")
    List<Alerta> findNaoDescartados(@Param("usuarioId") Long usuarioId);
}

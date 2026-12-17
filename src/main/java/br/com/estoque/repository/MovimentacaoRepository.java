package br.com.estoque.repository;

import br.com.estoque.domain.Movimentacao;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.OffsetDateTime;

public interface MovimentacaoRepository extends JpaRepository<Movimentacao, Long>, JpaSpecificationExecutor<Movimentacao> {

    @Override
    @EntityGraph(attributePaths = {"produto"})
    Page<Movimentacao> findAll(Specification<Movimentacao> spec, Pageable pageable);

    boolean existsByProdutoId(Long produtoId);

    long countByDataMovimentacaoGreaterThanEqual(OffsetDateTime desde);
}

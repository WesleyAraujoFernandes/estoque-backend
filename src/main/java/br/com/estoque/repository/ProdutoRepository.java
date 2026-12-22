package br.com.estoque.repository;

import br.com.estoque.domain.Produto;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ProdutoRepository extends JpaRepository<Produto, Long>, JpaSpecificationExecutor<Produto> {

    /** Carrega categoria e fornecedor junto para evitar N+1 na listagem. */
    @Override
    @EntityGraph(attributePaths = {"categoria", "fornecedor"})
    Page<Produto> findAll(Specification<Produto> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"categoria", "fornecedor"})
    Optional<Produto> findWithRelacionamentosById(Long id);

    /** Trava a linha do produto enquanto o saldo é alterado (evita saldo errado em saídas simultâneas). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produto p where p.id = :id")
    Optional<Produto> findByIdParaAtualizacao(@Param("id") Long id);

    /** Trava todos, em ordem de id (a mesma das comandas, para evitar deadlock). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produto p order by p.id")
    List<Produto> findAllParaAtualizacao();

    boolean existsBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCaseAndIdNot(String sku, Long id);

    boolean existsByCategoriaId(Long categoriaId);

    boolean existsByFornecedorId(Long fornecedorId);

    @Query("select count(p) from Produto p where p.ativo = true")
    long contarAtivos();

    @EntityGraph(attributePaths = {"categoria", "fornecedor"})
    @Query("select p from Produto p where p.ativo = true and p.quantidade <= p.estoqueMinimo")
    List<Produto> findParaReposicao();

    @Query("select count(p) from Produto p where p.ativo = true and p.quantidade <= p.estoqueMinimo")
    long contarAbaixoDoMinimo();

    /** Ativos sem estoque (saldo zero). Também estão entre os que precisam de reposição. */
    @Query("select count(p) from Produto p where p.ativo = true and p.quantidade <= 0")
    long contarSemEstoque();

    @Query("select coalesce(sum(p.precoCusto * p.quantidade), 0) from Produto p where p.ativo = true")
    BigDecimal valorTotalEmEstoque();
}

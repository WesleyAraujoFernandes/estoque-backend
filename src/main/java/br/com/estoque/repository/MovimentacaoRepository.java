package br.com.estoque.repository;

import br.com.estoque.domain.Movimentacao;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MovimentacaoRepository extends JpaRepository<Movimentacao, Long>, JpaSpecificationExecutor<Movimentacao> {

    @Override
    @EntityGraph(attributePaths = {"produto", "fornecedor", "canceladaPor"})
    Page<Movimentacao> findAll(Specification<Movimentacao> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"produto", "fornecedor", "canceladaPor"})
    List<Movimentacao> findByIdIn(Collection<Long> ids);

    /** Movimentações do mesmo dia (local), produto e tipo. */
    interface Grupo {
        LocalDate getDia();
        Long getProdutoId();
        String getProdutoSku();
        String getProdutoNome();
        String getTipo();
        long getMovimentacoes();
        long getVariacao();
        Instant getPrimeira();
        Instant getUltima();
        Long getUltimoId();
    }

    /** Dias mais recentes primeiro; no mesmo dia, os grupos com movimentação mais recente. */
    @Query(nativeQuery = true, value = """
            SELECT x.dia AS "dia", x.produto_id AS "produtoId", p.sku AS "produtoSku", p.nome AS "produtoNome",
                   x.tipo AS "tipo", count(*) AS "movimentacoes",
                   sum(x.saldo_posterior - x.saldo_anterior) AS "variacao",
                   min(x.data_movimentacao) AS "primeira", max(x.data_movimentacao) AS "ultima",
                   max(x.id) AS "ultimoId"
            FROM (SELECT m.*, CAST(m.data_movimentacao AT TIME ZONE :zona AS date) AS dia FROM movimentacao m
                  WHERE m.data_movimentacao >= :inicio AND m.data_movimentacao < :fim
                    AND (CAST(:produtoId AS bigint) IS NULL OR m.produto_id = :produtoId)
                    AND (CAST(:tipo AS varchar) IS NULL OR m.tipo = :tipo)) x
            JOIN produto p ON p.id = x.produto_id
            GROUP BY x.dia, x.produto_id, p.sku, p.nome, x.tipo
            ORDER BY x.dia DESC, max(x.id) DESC
            """, countQuery = """
            SELECT count(*) FROM (
                SELECT 1 FROM (SELECT m.produto_id, m.tipo,
                                      CAST(m.data_movimentacao AT TIME ZONE :zona AS date) AS dia
                               FROM movimentacao m
                               WHERE m.data_movimentacao >= :inicio AND m.data_movimentacao < :fim
                                 AND (CAST(:produtoId AS bigint) IS NULL OR m.produto_id = :produtoId)
                                 AND (CAST(:tipo AS varchar) IS NULL OR m.tipo = :tipo)) x
                GROUP BY x.dia, x.produto_id, x.tipo) g
            """)
    Page<Grupo> agrupar(@Param("produtoId") Long produtoId, @Param("tipo") String tipo,
                        @Param("inicio") OffsetDateTime inicio, @Param("fim") OffsetDateTime fim,
                        @Param("zona") String zona, Pageable pageable);

    @Query("select m.produto.id from Movimentacao m where m.id = :id")
    Optional<Long> buscarProdutoId(@Param("id") Long id);

    /** Entradas que mudaram o custo do produto, da mais recente para a mais antiga. */
    List<Movimentacao> findByProdutoIdAndCustoUnitarioIsNotNullOrderByIdDesc(Long produtoId);

    boolean existsByFornecedorId(Long fornecedorId);

    boolean existsByProdutoId(Long produtoId);

    long countByDataMovimentacaoGreaterThanEqual(OffsetDateTime desde);
}

package br.com.estoque.repository;

import br.com.estoque.domain.Comanda;
import br.com.estoque.domain.StatusComanda;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ComandaRepository extends JpaRepository<Comanda, Long>, JpaSpecificationExecutor<Comanda> {

    /** Comanda com itens e produtos (tela de atendimento). */
    @EntityGraph(attributePaths = {"itens", "itens.produto"})
    Optional<Comanda> findDetalhadaById(Long id);

    /** Abertas com os itens, para mostrar subtotal e quantidade no painel. */
    @EntityGraph(attributePaths = {"itens"})
    List<Comanda> findByStatusOrderByNumeroAsc(StatusComanda status);

    boolean existsByNumeroAndStatus(int numero, StatusComanda status);

    boolean existsByNumeroAndStatusAndIdNot(int numero, StatusComanda status, Long id);

    /** Próximo número de venda de balcão (sequência própria; números de vendas desfeitas não voltam). */
    @Query(value = "SELECT nextval('venda_balcao_numero_seq')", nativeQuery = true)
    long proximoNumeroBalcao();
}

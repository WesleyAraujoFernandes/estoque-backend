package br.com.estoque.repository;

import br.com.estoque.domain.GarcomDesconto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface GarcomDescontoRepository extends JpaRepository<GarcomDesconto, Long> {

    @EntityGraph(attributePaths = {"lancadoPor", "canceladoPor"})
    Page<GarcomDesconto> findByGarcomId(Long garcomId, Pageable pageable);

    /** Os que valem (não cancelados) entre os dias, inclusive. */
    @EntityGraph(attributePaths = {"lancadoPor"})
    List<GarcomDesconto> findByGarcomIdAndCanceladoEmIsNullAndDataBetweenOrderByDataAscIdAsc(
            Long garcomId, LocalDate inicio, LocalDate fim);

    Optional<GarcomDesconto> findByIdAndGarcomId(Long id, Long garcomId);
}

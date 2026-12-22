package br.com.estoque.repository;

import br.com.estoque.domain.GarcomDesconto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GarcomDescontoRepository extends JpaRepository<GarcomDesconto, Long> {

    @EntityGraph(attributePaths = {"lancadoPor", "canceladoPor"})
    Page<GarcomDesconto> findByGarcomId(Long garcomId, Pageable pageable);

    Optional<GarcomDesconto> findByIdAndGarcomId(Long id, Long garcomId);
}

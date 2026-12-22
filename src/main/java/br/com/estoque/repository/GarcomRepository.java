package br.com.estoque.repository;

import br.com.estoque.domain.Garcom;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GarcomRepository extends JpaRepository<Garcom, Long> {

    Page<Garcom> findByNomeContainingIgnoreCase(String nome, Pageable pageable);
}

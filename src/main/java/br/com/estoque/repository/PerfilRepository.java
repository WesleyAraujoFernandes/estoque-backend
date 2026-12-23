package br.com.estoque.repository;

import br.com.estoque.domain.Perfil;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PerfilRepository extends JpaRepository<Perfil, Long> {

    @EntityGraph(attributePaths = "permissoes")
    List<Perfil> findAllByOrderByAdminDescNomeAsc();

    Optional<Perfil> findByAdminTrue();

    boolean existsByNomeIgnoreCase(String nome);

    boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}

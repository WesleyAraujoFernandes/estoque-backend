package br.com.estoque.repository;

import br.com.estoque.domain.Usuario;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmailIgnoreCase(String email);

    /** Com o perfil e as permissões: é a consulta feita a cada requisição. */
    @EntityGraph(attributePaths = {"perfil", "perfil.permissoes"})
    Optional<Usuario> findByKeycloakId(String keycloakId);

    List<Usuario> findByKeycloakIdIsNull();

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /** O login que já usa este garçom. */
    Optional<Usuario> findByGarcomId(Long garcomId);

    @Override
    @EntityGraph(attributePaths = {"perfil", "garcom"})
    List<Usuario> findAll(Sort sort);

    long countByPerfilAdminTrueAndAtivoTrue();

    long countByPerfilId(Long perfilId);

    /** Pares [id do perfil, quantidade de usuários]. */
    @Query("select u.perfil.id, count(u) from Usuario u group by u.perfil.id")
    List<Object[]> contarPorPerfil();
}

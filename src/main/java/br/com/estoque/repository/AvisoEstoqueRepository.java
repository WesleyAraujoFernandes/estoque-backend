package br.com.estoque.repository;

import br.com.estoque.domain.AvisoEstoque;
import br.com.estoque.domain.Perfil;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AvisoEstoqueRepository extends JpaRepository<AvisoEstoque, Long> {

    /** Usuários com aviso ligado que ainda podem recebê-lo (ativos e com um dos perfis). */
    @Query("""
            select a.usuarioId from AvisoEstoque a join a.usuario u
            where a.ativo = true and u.ativo = true and u.perfil in :perfis
            order by a.usuarioId""")
    List<Long> idsComAvisoLigado(@Param("perfis") Collection<Perfil> perfis);

    /** Trava a linha: a verificação e a confirmação não se atropelam. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AvisoEstoque a join fetch a.usuario where a.usuarioId = :usuarioId")
    Optional<AvisoEstoque> buscarParaAtualizacao(@Param("usuarioId") Long usuarioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AvisoEstoque a join fetch a.usuario where a.token = :token")
    Optional<AvisoEstoque> buscarPorTokenParaAtualizacao(@Param("token") String token);
}

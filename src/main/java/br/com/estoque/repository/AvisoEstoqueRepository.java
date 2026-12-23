package br.com.estoque.repository;

import br.com.estoque.domain.AvisoEstoque;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AvisoEstoqueRepository extends JpaRepository<AvisoEstoque, Long> {

    /** Usuários com aviso ligado que ainda podem recebê-lo (ativos e com acesso aos alertas). */
    @Query("""
            select a.usuarioId from AvisoEstoque a join a.usuario u join u.perfil p
            where a.ativo = true and u.ativo = true
              and (p.admin = true or exists (
                  select 1 from Perfil p2 join p2.permissoes x
                  where p2.id = p.id
                    and x.modulo = br.com.estoque.domain.Modulo.ALERTAS
                    and x.acao = br.com.estoque.domain.Acao.CONSULTAR))
            order by a.usuarioId""")
    List<Long> idsComAvisoLigado();

    /** Trava a linha: a verificação e a confirmação não se atropelam. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AvisoEstoque a join fetch a.usuario where a.usuarioId = :usuarioId")
    Optional<AvisoEstoque> buscarParaAtualizacao(@Param("usuarioId") Long usuarioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AvisoEstoque a join fetch a.usuario where a.token = :token")
    Optional<AvisoEstoque> buscarPorTokenParaAtualizacao(@Param("token") String token);
}

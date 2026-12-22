package br.com.estoque.repository;

import br.com.estoque.domain.AlertaUsuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** As gravações são "insere ou atualiza" numa instrução só: dois cliques seguidos não dão erro. */
public interface AlertaUsuarioRepository extends JpaRepository<AlertaUsuario, Long> {

    List<AlertaUsuario> findByUsuarioIdAndAlertaIdIn(Long usuarioId, Collection<Long> alertaIds);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO alerta_usuario (alerta_id, usuario_id, descartado_em)
            SELECT a.id, :usuarioId, now() FROM alerta a WHERE a.id IN (:ids) AND a.encerrado_em IS NULL
            ON CONFLICT (alerta_id, usuario_id) DO UPDATE SET descartado_em = excluded.descartado_em""")
    int descartar(@Param("usuarioId") Long usuarioId, @Param("ids") Collection<Long> ids);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO alerta_usuario (alerta_id, usuario_id, exibido_em)
            SELECT a.id, :usuarioId, now() FROM alerta a WHERE a.id IN (:ids) AND a.encerrado_em IS NULL
            ON CONFLICT (alerta_id, usuario_id) DO UPDATE SET exibido_em = excluded.exibido_em""")
    int registrarExibicao(@Param("usuarioId") Long usuarioId, @Param("ids") Collection<Long> ids);

    /** Desfaz o descarte de um usuário (e a exibição, para aparecer já no próximo login). */
    @Modifying
    @Query("delete from AlertaUsuario u where u.alertaId = :alertaId and u.usuarioId = :usuarioId")
    int restaurar(@Param("alertaId") Long alertaId, @Param("usuarioId") Long usuarioId);

    /** Faz o alerta voltar a aparecer para todos. */
    @Modifying
    @Query("delete from AlertaUsuario u where u.alertaId = :alertaId")
    int limpar(@Param("alertaId") Long alertaId);
}

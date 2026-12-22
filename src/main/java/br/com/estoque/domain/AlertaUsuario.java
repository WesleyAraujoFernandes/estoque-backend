package br.com.estoque.domain;

import jakarta.persistence.*;

import java.time.OffsetDateTime;

/** O que um usuário já fez com um alerta: quando viu no login e se descartou. */
@Entity
@Table(name = "alerta_usuario")
public class AlertaUsuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alerta_id", nullable = false)
    private Long alertaId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "exibido_em")
    private OffsetDateTime exibidoEm;

    @Column(name = "descartado_em")
    private OffsetDateTime descartadoEm;

    protected AlertaUsuario() {
    }

    public AlertaUsuario(Long alertaId, Long usuarioId, OffsetDateTime exibidoEm, OffsetDateTime descartadoEm) {
        this.alertaId = alertaId;
        this.usuarioId = usuarioId;
        this.exibidoEm = exibidoEm;
        this.descartadoEm = descartadoEm;
    }

    public Long getAlertaId() { return alertaId; }
    public Long getUsuarioId() { return usuarioId; }
    public OffsetDateTime getExibidoEm() { return exibidoEm; }
    public OffsetDateTime getDescartadoEm() { return descartadoEm; }
}

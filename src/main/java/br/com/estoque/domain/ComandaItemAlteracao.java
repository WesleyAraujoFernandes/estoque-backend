package br.com.estoque.domain;

import jakarta.persistence.*;

import java.time.OffsetDateTime;

/** Registro de cada mudança de quantidade de um item de comanda (lançamento somado, + ou −). */
@Entity
@Table(name = "comanda_item_alteracao")
public class ComandaItemAlteracao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comanda_item_id", nullable = false, updatable = false)
    private ComandaItem item;

    @Column(name = "quantidade_anterior", nullable = false, updatable = false)
    private int quantidadeAnterior;

    @Column(name = "quantidade_nova", nullable = false, updatable = false)
    private int quantidadeNova;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", updatable = false)
    private Usuario usuario;

    @Column(name = "alterado_em", nullable = false, updatable = false)
    private OffsetDateTime alteradoEm;

    protected ComandaItemAlteracao() {
    }

    ComandaItemAlteracao(ComandaItem item, int quantidadeAnterior, int quantidadeNova, Usuario usuario) {
        this.item = item;
        this.quantidadeAnterior = quantidadeAnterior;
        this.quantidadeNova = quantidadeNova;
        this.usuario = usuario;
        this.alteradoEm = OffsetDateTime.now();
    }

    public Long getId() { return id; }
    public int getQuantidadeAnterior() { return quantidadeAnterior; }
    public int getQuantidadeNova() { return quantidadeNova; }
    public Usuario getUsuario() { return usuario; }
    public OffsetDateTime getAlteradoEm() { return alteradoEm; }
}

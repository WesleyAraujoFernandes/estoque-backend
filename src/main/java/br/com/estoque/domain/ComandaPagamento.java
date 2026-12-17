package br.com.estoque.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "comanda_pagamento")
public class ComandaPagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comanda_id", nullable = false, updatable = false)
    private Comanda comanda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private FormaPagamento forma;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal valor;

    protected ComandaPagamento() {
    }

    ComandaPagamento(Comanda comanda, FormaPagamento forma, BigDecimal valor) {
        this.comanda = comanda;
        this.forma = forma;
        this.valor = valor;
    }

    public Long getId() { return id; }
    public FormaPagamento getForma() { return forma; }
    public BigDecimal getValor() { return valor; }
}

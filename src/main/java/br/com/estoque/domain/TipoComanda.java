package br.com.estoque.domain;

public enum TipoComanda {
    /** Cliente na mesa: a comanda fica aberta enquanto ele consome e é fechada no fim. */
    MESA,
    /** Cliente no balcão: compra, paga na hora e vai embora (a venda já nasce fechada). */
    BALCAO
}

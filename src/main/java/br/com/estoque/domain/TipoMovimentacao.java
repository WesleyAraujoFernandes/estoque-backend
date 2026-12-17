package br.com.estoque.domain;

public enum TipoMovimentacao {
    /** Soma a quantidade ao saldo. */
    ENTRADA,
    /** Subtrai a quantidade do saldo (não permite saldo negativo). */
    SAIDA,
    /** Define o saldo como a quantidade contada (inventário). */
    AJUSTE
}

package br.com.estoque.domain;

public enum StatusComanda {
    /** Em atendimento: aceita itens. */
    ABERTA,
    /** Paga; o estoque foi baixado. */
    FECHADA,
    /** Descartada sem cobrança; o estoque não foi alterado. */
    CANCELADA
}

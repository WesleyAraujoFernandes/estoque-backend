package br.com.estoque.domain;

/** Periodicidade do aviso de estoque baixo. */
public enum ModoAviso {
    /** A cada N horas enquanto houver produto não confirmado. */
    INTERVALO,
    /** Uma vez por dia, no horário escolhido. */
    DIARIO
}

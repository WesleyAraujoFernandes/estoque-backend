package br.com.estoque.domain;

/** O que um perfil pode fazer num módulo. As demais ações só valem junto com CONSULTAR. */
public enum Acao {
    CONSULTAR,
    INCLUIR,
    ALTERAR,
    /** Excluir, cancelar, estornar, ativar e inativar. */
    EXCLUIR
}

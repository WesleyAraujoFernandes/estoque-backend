package br.com.estoque.domain;

/** O que um perfil pode fazer num módulo. As demais ações só valem junto com CONSULTAR. */
public enum Acao {
    CONSULTAR,
    INCLUIR,
    ALTERAR,
    /** Fechar a conta, vender no balcão e cancelar comanda aberta. Só existe em COMANDAS. */
    FECHAR,
    /** Excluir, cancelar, estornar, ativar e inativar. */
    EXCLUIR
}

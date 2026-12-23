package br.com.estoque.security;

/**
 * Consultas que mais de um módulo usa. Ex.: para lançar um item na comanda é preciso listar os
 * produtos, mesmo sem acesso à tela de produtos.
 */
public final class ConsultaCompartilhada {

    public static final String PRODUTOS =
            "hasAnyAuthority('PRODUTOS_CONSULTAR', 'COMANDAS_CONSULTAR', 'MOVIMENTACOES_CONSULTAR')";
    public static final String CATEGORIAS =
            "hasAnyAuthority('CATEGORIAS_CONSULTAR', 'PRODUTOS_CONSULTAR', 'RELATORIO_ESTOQUE_CONSULTAR')";
    /** A lista traz os contatos: só para quem escolhe o fornecedor num formulário ou filtro. */
    public static final String FORNECEDORES = "hasAnyAuthority('FORNECEDORES_CONSULTAR', 'PRODUTOS_INCLUIR', "
            + "'PRODUTOS_ALTERAR', 'PRODUTOS_EXCLUIR', 'MOVIMENTACOES_INCLUIR', 'RELATORIO_COMPRAS_CONSULTAR')";

    private ConsultaCompartilhada() {
    }
}

package br.com.estoque.domain;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static br.com.estoque.domain.Acao.ALTERAR;
import static br.com.estoque.domain.Acao.CONSULTAR;
import static br.com.estoque.domain.Acao.EXCLUIR;
import static br.com.estoque.domain.Acao.FECHAR;
import static br.com.estoque.domain.Acao.INCLUIR;

/**
 * Módulos que podem ser liberados num perfil, na ordem do menu, com as ações que existem em cada um.
 * Usuários e perfis não estão aqui: são só do administrador.
 */
public enum Modulo {
    COMANDAS("Comandas e balcão", "Atendimento",
            "Incluir: abrir comanda. Alterar: lançar itens e registrar atendimento. "
                    + "Fechar: receber a conta, vender no balcão, cancelar comanda aberta e escolher o garçom; "
                    + "sem isso, a comanda sai no nome do garçom ligado ao usuário. "
                    + "Excluir: estornar comanda já fechada.",
            CONSULTAR, INCLUIR, ALTERAR, FECHAR, EXCLUIR),
    MOVIMENTACOES("Movimentações", "Estoque",
            "Incluir: registrar entrada, saída e ajuste. Excluir: cancelar compra.",
            CONSULTAR, INCLUIR, EXCLUIR),
    ALERTAS("Alertas", "Estoque",
            "Consultar: ver alertas e receber os avisos de estoque baixo. Alterar: ativar e mudar a periodicidade.",
            CONSULTAR, ALTERAR),
    PRODUTOS("Produtos", "Cadastros", "Excluir: ativar e inativar.", CONSULTAR, INCLUIR, ALTERAR, EXCLUIR),
    CATEGORIAS("Tipos de produto", "Cadastros", null, CONSULTAR, INCLUIR, ALTERAR, EXCLUIR),
    FORNECEDORES("Fornecedores", "Cadastros", "Excluir: também ativar e inativar.",
            CONSULTAR, INCLUIR, ALTERAR, EXCLUIR),
    GARCONS("Garçons", "Cadastros",
            "Consultar: mostra salário, comissões e descontos. Alterar: também lançar desconto. "
                    + "Excluir: ativar, inativar e cancelar desconto.",
            CONSULTAR, INCLUIR, ALTERAR, EXCLUIR),
    RELATORIO_VENDAS("Vendas", "Relatórios", null, CONSULTAR),
    RELATORIO_PRODUTOS("Mais vendidos", "Relatórios", null, CONSULTAR),
    RELATORIO_ESTOQUE("Posição do estoque", "Relatórios", null, CONSULTAR),
    RELATORIO_COMPRAS("Compras", "Relatórios", null, CONSULTAR),
    RELATORIO_CANCELAMENTOS("Cancelamentos e ajustes", "Relatórios", null, CONSULTAR);

    private final String nome;
    private final String secao;
    private final String observacao;
    private final Set<Acao> acoes;

    Modulo(String nome, String secao, String observacao, Acao... acoes) {
        this.nome = nome;
        this.secao = secao;
        this.observacao = observacao;
        this.acoes = Collections.unmodifiableSet(EnumSet.copyOf(List.of(acoes)));
    }

    public String getNome() { return nome; }
    public String getSecao() { return secao; }
    public String getObservacao() { return observacao; }
    public Set<Acao> getAcoes() { return acoes; }
}

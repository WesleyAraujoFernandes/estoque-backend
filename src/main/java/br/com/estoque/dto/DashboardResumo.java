package br.com.estoque.dto;

import java.math.BigDecimal;

public record DashboardResumo(
        long totalProdutosAtivos,
        /** Ativos no estoque mínimo ou abaixo (precisam de reposição). */
        long produtosAbaixoDoMinimo,
        /** Ativos com saldo zero (já contados em produtosAbaixoDoMinimo). */
        long produtosSemEstoque,
        BigDecimal valorTotalEmEstoque,
        long movimentacoesHoje
) {
}

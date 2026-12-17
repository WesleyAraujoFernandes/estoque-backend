package br.com.estoque.dto;

import java.math.BigDecimal;

public record DashboardResumo(
        long totalProdutosAtivos,
        long produtosAbaixoDoMinimo,
        BigDecimal valorTotalEmEstoque,
        long movimentacoesHoje
) {
}

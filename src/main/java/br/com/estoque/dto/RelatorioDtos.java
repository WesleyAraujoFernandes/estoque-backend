package br.com.estoque.dto;

import br.com.estoque.domain.FormaPagamento;
import br.com.estoque.domain.TipoComanda;
import br.com.estoque.domain.UnidadeMedida;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Respostas de /api/relatorios. Períodos são em datas locais (fuso app.zona), fim inclusivo. */
public final class RelatorioDtos {

    private RelatorioDtos() {
    }

    // ---------- Vendas ----------

    /**
     * Comandas FECHADAS no período (pela data do fechamento). Vendas fechadas e depois canceladas
     * (estornadas) não entram.
     */
    public record VendasResponse(
            LocalDate dataInicio,
            LocalDate dataFim,
            long comandas,
            /** Valor dos itens, antes de taxa e desconto. */
            BigDecimal subtotal,
            BigDecimal taxaServico,
            BigDecimal descontos,
            /** O que foi cobrado: subtotal + taxa − desconto. */
            BigDecimal faturamento,
            BigDecimal ticketMedio,
            /** Valor recebido por forma; o troco já sai do dinheiro. */
            List<VendaPorForma> porForma,
            /** Mesa x balcão (só os tipos com venda no período). */
            List<VendaPorTipo> porTipo,
            /** Um registro por dia do período, inclusive os sem venda. */
            List<VendaPorDia> porDia,
            /** 24 registros (0 a 23h, hora local do fechamento), somando todos os dias do período. */
            List<VendaPorHora> porHora
    ) {
    }

    public record VendaPorForma(FormaPagamento forma, BigDecimal valor) {
    }

    public record VendaPorTipo(TipoComanda tipo, long comandas, BigDecimal faturamento) {
    }

    public record VendaPorDia(LocalDate data, long comandas, BigDecimal faturamento) {
    }

    public record VendaPorHora(int hora, long comandas, BigDecimal faturamento) {
    }

    // ---------- Produtos mais vendidos ----------

    public record ProdutosVendidosResponse(
            LocalDate dataInicio,
            LocalDate dataFim,
            long quantidadeTotal,
            BigDecimal faturamentoTotal,
            BigDecimal custoTotal,
            BigDecimal margemTotal,
            List<ProdutoVendido> produtos
    ) {
    }

    /**
     * Faturamento = quantidade × preço cobrado em cada lançamento (sem taxa e desconto).
     * Custo estimado = quantidade × preço de custo do produto no fechamento de cada venda
     * (nas vendas anteriores à V14, o custo que valia na migração).
     */
    public record ProdutoVendido(
            Long produtoId,
            String sku,
            String nome,
            String categoria,
            UnidadeMedida unidade,
            long quantidade,
            BigDecimal faturamento,
            BigDecimal custoEstimado,
            BigDecimal margem,
            /** Margem sobre o faturamento, em %; null se o faturamento for zero. */
            BigDecimal margemPercentual
    ) {
    }

    // ---------- Posição do estoque ----------

    public record EstoqueResponse(
            long produtos,
            long unidades,
            long abaixoDoMinimo,
            BigDecimal valorCusto,
            BigDecimal valorVenda,
            List<PosicaoEstoque> itens
    ) {
    }

    public record PosicaoEstoque(
            Long produtoId,
            String sku,
            String nome,
            Long categoriaId,
            String categoria,
            UnidadeMedida unidade,
            int quantidade,
            int estoqueMinimo,
            Integer estoqueIdeal,
            /** Quanto comprar para chegar ao estoque ideal (só quando no mínimo ou abaixo). */
            Integer sugestaoReposicao,
            BigDecimal precoCusto,
            BigDecimal precoVenda,
            BigDecimal valorCusto,
            BigDecimal valorVenda,
            /** Mesmo critério do início: saldo menor ou igual ao mínimo. */
            boolean abaixoDoMinimo
    ) {
    }

    // ---------- Compras ----------

    /** Entradas registradas como compra (com fornecedor) e não canceladas, pelo preço pago na época. */
    public record ComprasResponse(
            LocalDate dataInicio,
            LocalDate dataFim,
            BigDecimal total,
            List<CompraPorFornecedor> porFornecedor,
            List<CompraPorProduto> porProduto,
            /** Um registro por dia do período, inclusive os sem compra. */
            List<CompraPorDia> porDia,
            /** Mais recentes primeiro. */
            List<CompraItem> itens
    ) {
    }

    public record CompraPorFornecedor(Long fornecedorId, String nome, long compras, BigDecimal total) {
    }

    public record CompraPorDia(LocalDate data, long compras, BigDecimal total) {
    }

    /** Preços por unidade, com 4 casas: embalagens de tamanhos diferentes diferem em frações de centavo. */
    public record CompraPorProduto(
            Long produtoId,
            String sku,
            String nome,
            UnidadeMedida unidade,
            long compras,
            long quantidade,
            BigDecimal total,
            BigDecimal precoMedio,
            /** Última compra antes do período ou, se não houve, a primeira dele. Null se só há uma compra. */
            BigDecimal precoAnterior,
            BigDecimal precoAtual,
            /** Do anterior para o atual, em %; null sem preço anterior. */
            BigDecimal variacaoPercentual
    ) {
    }

    public record CompraItem(
            Long id,
            OffsetDateTime data,
            Long fornecedorId,
            String fornecedor,
            Long produtoId,
            String sku,
            String produto,
            UnidadeMedida unidade,
            int quantidade,
            BigDecimal precoEmbalagem,
            int unidadesPorEmbalagem,
            BigDecimal precoUnitario,
            BigDecimal total,
            String documento
    ) {
    }

    // ---------- Cancelamentos e ajustes ----------

    public record CancelamentosResponse(
            LocalDate dataInicio,
            LocalDate dataFim,
            List<ComandaCancelada> comandas,
            List<ItemRetirado> itensRetirados,
            List<AjusteEstoque> ajustes,
            List<CompraCancelada> compras,
            /** Soma do valor de custo das diferenças negativas dos ajustes (perdas). */
            BigDecimal valorPerdasAjuste
    ) {
    }

    /** estornada = foi fechada (estoque baixado e cobrada) e depois cancelada. */
    public record ComandaCancelada(
            Long id,
            TipoComanda tipo,
            int numero,
            String mesa,
            String cliente,
            boolean estornada,
            BigDecimal valor,
            String motivo,
            String canceladaPor,
            OffsetDateTime canceladaEm
    ) {
    }

    /**
     * Item cancelado ou quantidade diminuída numa comanda (antes do fechamento, sem efeito no estoque).
     * Para cancelamento, quantidadeAnterior = quantidade do item e quantidadeNova = 0.
     */
    public record ItemRetirado(
            Long comandaId,
            int numeroComanda,
            String produto,
            int quantidadeAnterior,
            int quantidadeNova,
            BigDecimal valorRetirado,
            String usuario,
            OffsetDateTime quando
    ) {
    }

    /** Compra cancelada no período (pela data do cancelamento). */
    public record CompraCancelada(
            Long id,
            OffsetDateTime data,
            String fornecedor,
            String produto,
            int quantidade,
            BigDecimal total,
            String motivo,
            String canceladaPor,
            OffsetDateTime canceladaEm
    ) {
    }

    public record AjusteEstoque(
            Long id,
            String sku,
            String produto,
            int saldoAnterior,
            int saldoPosterior,
            int diferenca,
            /** diferença × preço de custo do produto na hora do ajuste. */
            BigDecimal valorCusto,
            String observacao,
            OffsetDateTime data
    ) {
    }
}

package br.com.estoque.controller;

import br.com.estoque.dto.RelatorioDtos.CancelamentosResponse;
import br.com.estoque.dto.RelatorioDtos.ComprasResponse;
import br.com.estoque.dto.RelatorioDtos.EstoqueResponse;
import br.com.estoque.dto.RelatorioDtos.ProdutosVendidosResponse;
import br.com.estoque.dto.RelatorioDtos.VendasResponse;
import br.com.estoque.service.RelatorioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Relatórios gerenciais: só ADMIN e GERENTE. Períodos em datas (fim inclusivo), até um ano. */
@RestController
@RequestMapping("/api/relatorios")
@Tag(name = "Relatórios")
@PreAuthorize("hasAnyRole('ADMIN', 'GERENTE')")
public class RelatorioController {

    private final RelatorioService service;

    public RelatorioController(RelatorioService service) {
        this.service = service;
    }

    @GetMapping("/vendas")
    @Operation(summary = "Comandas fechadas no período: faturamento, formas de pagamento e vendas por dia")
    public VendasResponse vendas(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim) {
        return service.vendas(dataInicio, dataFim);
    }

    @GetMapping("/produtos-vendidos")
    @Operation(summary = "Ranking de produtos vendidos no período, com custo e margem da época de cada venda")
    public ProdutosVendidosResponse produtosVendidos(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim) {
        return service.produtosVendidos(dataInicio, dataFim);
    }

    @GetMapping("/estoque")
    @Operation(summary = "Posição atual do estoque dos produtos ativos")
    public EstoqueResponse estoque(
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(defaultValue = "false") boolean somenteAbaixoDoMinimo) {
        return service.estoque(categoriaId, somenteAbaixoDoMinimo);
    }

    @GetMapping("/compras")
    @Operation(summary = "Compras do período: gasto por fornecedor e por dia, e variação do preço de cada produto")
    public ComprasResponse compras(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @RequestParam(required = false) Long fornecedorId) {
        return service.compras(dataInicio, dataFim, fornecedorId);
    }

    @GetMapping("/cancelamentos")
    @Operation(summary = "Comandas e compras canceladas, itens retirados de comandas e ajustes de estoque no período")
    public CancelamentosResponse cancelamentos(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim) {
        return service.cancelamentos(dataInicio, dataFim);
    }
}

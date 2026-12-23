package br.com.estoque.service;

import br.com.estoque.domain.UnidadeMedida;
import br.com.estoque.dto.RelatorioDtos.CompraItem;
import br.com.estoque.dto.RelatorioDtos.ComprasResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RelatorioComprasTest {

    private static final LocalDate DIA_1 = LocalDate.of(2026, 12, 1);

    @Test
    void somaPorFornecedorEPorDiaDoMaiorGastoParaOMenor() {
        // 01h UTC do dia 3 ainda é dia 2 em São Paulo
        var r = resumir(Map.of(),
                compra(3, "2026-12-03T01:00:00Z", 1, 10, 24, "50.00", 12),
                compra(2, "2026-12-01T15:00:00Z", 2, 10, 24, "120.00", 24),
                compra(1, "2026-12-01T12:00:00Z", 1, 11, 6, "2.50", 1));

        assertThat(r.total()).isEqualByComparingTo("235.00");
        assertThat(r.porFornecedor()).extracting("fornecedorId", "compras", "total")
                .containsExactly(tupla(2L, 1L, "120.00"), tupla(1L, 2L, "115.00"));
        assertThat(r.porDia()).extracting("compras").containsExactly(2L, 1L, 0L);
        assertThat(r.porDia().get(1).total()).isEqualByComparingTo("100.00");
    }

    @Test
    void variacaoVaiDoPrimeiroPrecoDoPeriodoAoUltimo() {
        var p = resumir(Map.of(),
                compra(3, "2026-12-03T12:00:00Z", 1, 10, 12, "66.00", 12),
                compra(2, "2026-12-02T12:00:00Z", 1, 10, 24, "80.00", 12),
                compra(1, "2026-12-01T12:00:00Z", 2, 10, 24, "120.00", 24)).porProduto().getFirst();

        assertThat(p.precoAnterior()).isEqualByComparingTo("5.00");
        assertThat(p.precoAtual()).isEqualByComparingTo("5.50");
        assertThat(p.variacaoPercentual()).isEqualByComparingTo("10.0");
        assertThat(p.quantidade()).isEqualTo(60);
        assertThat(p.precoMedio()).isEqualByComparingTo("5.7667"); // 346 / 60
    }

    @Test
    void comparaComAUltimaCompraAntesDoPeriodo() {
        var p = resumir(Map.of(10L, new BigDecimal("4.0000")),
                compra(1, "2026-12-01T12:00:00Z", 1, 10, 12, "36.00", 12)).porProduto().getFirst();

        assertThat(p.precoAnterior()).isEqualByComparingTo("4");
        assertThat(p.variacaoPercentual()).isEqualByComparingTo("-25.0");
    }

    @Test
    void umaSoCompraNaoTemVariacaoESemComprasOsDiasFicamZerados() {
        var p = resumir(Map.of(), compra(1, "2026-12-01T12:00:00Z", 1, 10, 12, "36.00", 12)).porProduto().getFirst();
        assertThat(p.precoAnterior()).isNull();
        assertThat(p.variacaoPercentual()).isNull();

        var vazio = resumir(Map.of());
        assertThat(vazio.total()).isEqualByComparingTo("0");
        assertThat(vazio.porDia()).hasSize(3);
        assertThat(vazio.porProduto()).isEmpty();
    }

    private static org.assertj.core.groups.Tuple tupla(Long id, Long compras, String total) {
        return org.assertj.core.groups.Tuple.tuple(id, compras, new BigDecimal(total));
    }

    private static ComprasResponse resumir(Map<Long, BigDecimal> anteriores, CompraItem... itens) {
        return RelatorioService.resumirCompras(DIA_1, DIA_1.plusDays(2), List.of(itens), anteriores,
                ZoneId.of("America/Sao_Paulo"));
    }

    private static CompraItem compra(long id, String quando, long fornecedor, long produto, int quantidade,
            String preco, int unidades) {
        BigDecimal p = new BigDecimal(preco);
        return new CompraItem(id, OffsetDateTime.parse(quando), fornecedor, "Fornecedor " + fornecedor, produto,
                "SKU-" + produto, "Produto " + produto, UnidadeMedida.UN, quantidade, p, unidades,
                p.divide(BigDecimal.valueOf(unidades), 4, RoundingMode.HALF_UP),
                p.multiply(BigDecimal.valueOf(quantidade / unidades)), null);
    }
}

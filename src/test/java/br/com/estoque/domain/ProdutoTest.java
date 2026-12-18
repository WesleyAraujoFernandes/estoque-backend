package br.com.estoque.domain;

import br.com.estoque.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProdutoTest {

    private Produto produto;

    @BeforeEach
    void setUp() {
        produto = new Produto("SKU-1", "Caneta azul");
        produto.aplicarMovimentacao(TipoMovimentacao.ENTRADA, 10);
    }

    @Test
    void entradaSomaAoSaldo() {
        assertThat(produto.aplicarMovimentacao(TipoMovimentacao.ENTRADA, 5)).isEqualTo(15);
    }

    @Test
    void saidaSubtraiDoSaldo() {
        assertThat(produto.aplicarMovimentacao(TipoMovimentacao.SAIDA, 4)).isEqualTo(6);
    }

    @Test
    void saidaMaiorQueSaldoEhRecusada() {
        assertThatThrownBy(() -> produto.aplicarMovimentacao(TipoMovimentacao.SAIDA, 11))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Estoque insuficiente");
        assertThat(produto.getQuantidade()).isEqualTo(10);
    }

    @Test
    void ajusteDefineNovoSaldo() {
        assertThat(produto.aplicarMovimentacao(TipoMovimentacao.AJUSTE, 3)).isEqualTo(3);
        assertThat(produto.aplicarMovimentacao(TipoMovimentacao.AJUSTE, 0)).isZero();
    }

    @Test
    void entradaComQuantidadeZeroEhRecusada() {
        assertThatThrownBy(() -> produto.aplicarMovimentacao(TipoMovimentacao.ENTRADA, 0))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void produtoInativoNaoMovimenta() {
        produto.inativar();
        assertThatThrownBy(() -> produto.aplicarMovimentacao(TipoMovimentacao.ENTRADA, 1))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("inativo");
    }

    // ---------- Reposição ----------

    private void minimoEIdeal(int minimo, Integer ideal) {
        produto.atualizarDados("SKU-1", "Caneta azul", null, UnidadeMedida.UN, java.math.BigDecimal.ONE,
                java.math.BigDecimal.TEN, minimo, null, null);
        produto.definirEstoqueIdeal(ideal);
    }

    @Test
    void precisaReporNoMinimoOuAbaixo() {
        minimoEIdeal(10, 30); // saldo 10
        assertThat(produto.isAbaixoDoMinimo()).isTrue();
        assertThat(produto.getSugestaoReposicao()).isEqualTo(20);

        produto.aplicarMovimentacao(TipoMovimentacao.ENTRADA, 1); // saldo 11
        assertThat(produto.isAbaixoDoMinimo()).isFalse();
        assertThat(produto.getSugestaoReposicao()).isNull();
    }

    @Test
    void zeradoSugereOIdealInteiro() {
        minimoEIdeal(5, 24);
        produto.aplicarMovimentacao(TipoMovimentacao.SAIDA, 10);
        assertThat(produto.getSugestaoReposicao()).isEqualTo(24);
    }

    @Test
    void semEstoqueIdealAvisaMasNaoSugere() {
        minimoEIdeal(10, null);
        assertThat(produto.isAbaixoDoMinimo()).isTrue();
        assertThat(produto.getSugestaoReposicao()).isNull();
    }

    @Test
    void estoqueIdealPrecisaSerMaiorQueOMinimo() {
        assertThatThrownBy(() -> minimoEIdeal(10, 10))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("maior que o estoque mínimo");
    }
}

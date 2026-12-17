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
}

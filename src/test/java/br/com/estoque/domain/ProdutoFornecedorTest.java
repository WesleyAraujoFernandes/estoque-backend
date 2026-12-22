package br.com.estoque.domain;

import br.com.estoque.domain.Produto.Oferta;
import br.com.estoque.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProdutoFornecedorTest {

    private final Produto cerveja = new Produto("CERV", "Cerveja lata");
    private final Fornecedor a = fornecedor(1L, "Atacado A");
    private final Fornecedor b = fornecedor(2L, "Bebidas B");
    private final Fornecedor c = fornecedor(3L, "Central C");

    @Test
    void comparaPeloPrecoDaUnidadeENaoDaEmbalagem() {
        // pack 12 por 42,00 = 3,50; engradado 24 por 79,20 = 3,30; avulsa 3,40
        cerveja.definirFornecedores(List.of(oferta(a, "42.00", 12), oferta(b, "79.20", 24), oferta(c, "3.40", 1)));

        assertThat(nomes()).containsExactly("Bebidas B", "Central C", "Atacado A");
        assertThat(cerveja.getFornecedoresPorPreco().get(0).getPrecoUnitario()).isEqualByComparingTo("3.30");
    }

    @Test
    void distingueFracoesDeCentavo() {
        cerveja.definirFornecedores(List.of(oferta(a, "40.00", 12), oferta(b, "79.90", 24)));

        assertThat(nomes()).containsExactly("Bebidas B", "Atacado A"); // 3,3292 e 3,3333
    }

    @Test
    void inativosESemPrecoFicamNoFim() {
        cerveja.definirFornecedores(List.of(oferta(a, "1.00", 1), oferta(b, null, 24), oferta(c, "5.00", 1)));
        a.inativar();

        assertThat(nomes()).containsExactly("Central C", "Atacado A", "Bebidas B");
    }

    @Test
    void editarMantemADataDoPrecoQueNaoMudouERemoveQuemSaiu() {
        cerveja.definirFornecedores(List.of(oferta(a, "42.00", 12), oferta(b, "80.00", 24)));
        ProdutoFornecedor deA = cerveja.getFornecedoresPorPreco().get(1);
        var quando = deA.getPrecoAtualizadoEm().minusDays(5);
        ReflectionTestUtils.setField(deA, "precoAtualizadoEm", quando);

        cerveja.definirFornecedores(List.of(oferta(a, "42", 12)));
        assertThat(cerveja.getFornecedoresPorPreco()).containsExactly(deA);
        assertThat(deA.getPrecoAtualizadoEm()).isEqualTo(quando);

        cerveja.definirFornecedores(List.of(oferta(a, "42.00", 15)));
        assertThat(deA.getPrecoAtualizadoEm()).isAfter(quando);
    }

    @Test
    void naoAceitaRepetidoNemInativoNovo() {
        assertThatThrownBy(() -> cerveja.definirFornecedores(List.of(oferta(a, "1", 1), oferta(a, "2", 1))))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("mais de uma vez");
        b.inativar();
        assertThatThrownBy(() -> cerveja.definirFornecedores(List.of(oferta(b, "1", 1))))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("inativo");
        assertThat(cerveja.getFornecedoresPorPreco()).isEmpty();
    }

    private List<String> nomes() {
        return cerveja.getFornecedoresPorPreco().stream().map(pf -> pf.getFornecedor().getNome()).toList();
    }

    private static Oferta oferta(Fornecedor f, String preco, int unidades) {
        return new Oferta(f, preco == null ? null : new BigDecimal(preco), unidades);
    }

    private static Fornecedor fornecedor(Long id, String nome) {
        Fornecedor f = new Fornecedor(nome, null, null, null, null);
        ReflectionTestUtils.setField(f, "id", id);
        return f;
    }
}

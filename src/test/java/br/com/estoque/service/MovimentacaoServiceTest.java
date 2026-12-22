package br.com.estoque.service;

import br.com.estoque.domain.Movimentacao;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoRequest;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.MovimentacaoRepository;
import br.com.estoque.repository.ProdutoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MovimentacaoServiceTest {

    @Mock
    private MovimentacaoRepository movimentacaoRepository;
    @Mock
    private ProdutoRepository produtoRepository;
    @Mock
    private AlertaService alertaService;

    private MovimentacaoService service;
    private Produto produto;

    @BeforeEach
    void setUp() {
        service = new MovimentacaoService(movimentacaoRepository, produtoRepository, alertaService,
                "America/Sao_Paulo");
        produto = new Produto("SKU-1", "Caneta azul");
        produto.aplicarMovimentacao(TipoMovimentacao.ENTRADA, 10);
    }

    @Test
    void registraSaidaComSaldos() {
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> inv.getArgument(0));

        var resp = service.movimentar(new MovimentacaoRequest(1L, TipoMovimentacao.SAIDA, 3, null, "NF 123", null));

        assertThat(resp.saldoAnterior()).isEqualTo(10);
        assertThat(resp.saldoPosterior()).isEqualTo(7);
        assertThat(produto.getQuantidade()).isEqualTo(7);
        verify(alertaService).sincronizar(produto);
    }

    @Test
    void entradaComCustoAtualizaPrecoDeCusto() {
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> inv.getArgument(0));

        service.movimentar(new MovimentacaoRequest(1L, TipoMovimentacao.ENTRADA, 5, new BigDecimal("2.50"), null, null));

        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("2.50");
        assertThat(produto.getQuantidade()).isEqualTo(15);
    }

    @Test
    void ajusteExigeObservacao() {
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));

        assertThatThrownBy(() -> service.movimentar(
                new MovimentacaoRequest(1L, TipoMovimentacao.AJUSTE, 8, null, null, " ")))
                .isInstanceOf(RegraNegocioException.class);
        verify(movimentacaoRepository, never()).save(any());
    }

    @Test
    void produtoInexistenteRetorna404() {
        when(produtoRepository.findByIdParaAtualizacao(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.movimentar(
                new MovimentacaoRequest(99L, TipoMovimentacao.ENTRADA, 1, null, null, null)))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }
}

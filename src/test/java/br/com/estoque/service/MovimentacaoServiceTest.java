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

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
    void agrupadasTrazemOsDadosDaMovimentacaoSoQuandoElaEhUnica() {
        var varias = grupo("SAIDA", 3, -5, 7L);
        var uma = grupo("ENTRADA", 1, 12, 2L);
        Movimentacao entrada = new Movimentacao(produto, TipoMovimentacao.ENTRADA, 12, 24, 36, null, "NF 1234", null);
        ReflectionTestUtils.setField(entrada, "id", 2L);
        when(movimentacaoRepository.agrupar(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(varias, uma)));
        when(movimentacaoRepository.findByIdIn(List.of(2L))).thenReturn(List.of(entrada));

        var linhas = service.listarAgrupadas(null, null, null, null, PageRequest.of(0, 20)).content();

        assertThat(linhas.get(0).variacao()).isEqualTo(-5);
        assertThat(linhas.get(0).movimentacoes()).isEqualTo(3);
        assertThat(linhas.get(0).unica()).isNull();
        assertThat(linhas.get(1).unica().documento()).isEqualTo("NF 1234");
    }

    @Test
    void agrupadasRecusamPeriodoInvertido() {
        assertThatThrownBy(() -> service.listarAgrupadas(null, null, LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 1), PageRequest.of(0, 20))).isInstanceOf(RegraNegocioException.class);
    }

    private static MovimentacaoRepository.Grupo grupo(String tipo, long movimentacoes, long variacao, Long ultimoId) {
        var g = mock(MovimentacaoRepository.Grupo.class);
        when(g.getTipo()).thenReturn(tipo);
        when(g.getMovimentacoes()).thenReturn(movimentacoes);
        when(g.getVariacao()).thenReturn(variacao);
        lenient().when(g.getUltimoId()).thenReturn(ultimoId);
        return g;
    }

    @Test
    void movimentacaoGuardaOCustoDaEpoca() {
        produto.atualizarCusto(new BigDecimal("4.00"));
        when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> inv.getArgument(0));

        Movimentacao ajuste = service.registrar(produto, TipoMovimentacao.AJUSTE, 8, null, null, "Contagem");
        Movimentacao entrada = service.registrar(produto, TipoMovimentacao.ENTRADA, 5, new BigDecimal("6.00"), null, null);

        assertThat(ajuste.getCustoProduto()).isEqualByComparingTo("4.00");
        assertThat(ajuste.getCustoUnitario()).isNull();
        assertThat(entrada.getCustoProduto()).isEqualByComparingTo("6.00");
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

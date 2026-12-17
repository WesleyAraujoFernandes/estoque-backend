package br.com.estoque.service;

import br.com.estoque.domain.*;
import br.com.estoque.dto.ComandaDtos.CancelarComandaRequest;
import br.com.estoque.dto.ComandaDtos.ComandaRequest;
import br.com.estoque.dto.ComandaDtos.FecharComandaRequest;
import br.com.estoque.dto.ComandaDtos.PagamentoRequest;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.ComandaRepository;
import br.com.estoque.repository.ProdutoRepository;
import br.com.estoque.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ComandaServiceTest {

    @Mock
    private ComandaRepository comandaRepository;
    @Mock
    private ProdutoRepository produtoRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private MovimentacaoService movimentacaoService;
    @Mock
    private EntityManager entityManager;

    private ComandaService service;
    private Comanda comanda;
    private Produto cerveja;
    private Produto porcao;

    @BeforeEach
    void setUp() {
        service = new ComandaService(comandaRepository, produtoRepository, usuarioRepository, movimentacaoService,
                entityManager, "America/Sao_Paulo");
        cerveja = produto(1L, "Cerveja long neck", "12.00", 10);
        porcao = produto(2L, "Porção de fritas", "30.00", 3);
        comanda = new Comanda(8, "12", null, null, null);
        ReflectionTestUtils.setField(comanda, "id", 100L);
        comanda.lancarItem(cerveja, 4, null, null);
        comanda.lancarItem(porcao, 1, null, null);
        comanda.lancarItem(cerveja, 2, null, null);
    }

    @Test
    void fecharBaixaEstoqueUmaSaidaPorProduto() {
        when(comandaRepository.findDetalhadaById(100L)).thenReturn(Optional.of(comanda));
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(cerveja));
        when(produtoRepository.findByIdParaAtualizacao(2L)).thenReturn(Optional.of(porcao));

        var resp = service.fechar(100L, new FecharComandaRequest(false, null, null,
                List.of(new PagamentoRequest(FormaPagamento.PIX, new BigDecimal("102.00")))), null);

        assertThat(resp.status()).isEqualTo(StatusComanda.FECHADA);
        assertThat(resp.total()).isEqualByComparingTo("102.00");
        verify(movimentacaoService).registrar(eq(cerveja), eq(TipoMovimentacao.SAIDA), eq(6), isNull(),
                eq("Comanda 8"), anyString());
        verify(movimentacaoService).registrar(eq(porcao), eq(TipoMovimentacao.SAIDA), eq(1), isNull(),
                eq("Comanda 8"), anyString());
        verifyNoMoreInteractions(movimentacaoService);
    }

    @Test
    void naoFechaSemEstoqueEListaOsProdutos() {
        porcao.aplicarMovimentacao(TipoMovimentacao.AJUSTE, 0); // sem porções em estoque
        when(comandaRepository.findDetalhadaById(100L)).thenReturn(Optional.of(comanda));
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(cerveja));
        when(produtoRepository.findByIdParaAtualizacao(2L)).thenReturn(Optional.of(porcao));

        assertThatThrownBy(() -> service.fechar(100L, new FecharComandaRequest(false, null, null,
                List.of(new PagamentoRequest(FormaPagamento.DINHEIRO, new BigDecimal("102.00")))), null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Porção de fritas (saldo 0, na comanda 1)");
        verifyNoInteractions(movimentacaoService);
    }

    @Test
    void cancelarComandaFechadaDevolveAoEstoque() {
        fecharComanda();
        reset(movimentacaoService);

        var resp = service.cancelar(100L, new CancelarComandaRequest("Cliente devolveu"), null, true);

        assertThat(resp.status()).isEqualTo(StatusComanda.CANCELADA);
        assertThat(resp.estornada()).isTrue();
        verify(movimentacaoService).registrar(eq(cerveja), eq(TipoMovimentacao.ENTRADA), eq(6), isNull(),
                eq("Estorno comanda 8"), contains("Cliente devolveu"));
        verify(movimentacaoService).registrar(eq(porcao), eq(TipoMovimentacao.ENTRADA), eq(1), isNull(),
                eq("Estorno comanda 8"), anyString());
        verifyNoMoreInteractions(movimentacaoService);
    }

    @Test
    void operadorNaoCancelaComandaFechada() {
        fecharComanda();
        reset(movimentacaoService);

        assertThatThrownBy(() -> service.cancelar(100L, new CancelarComandaRequest("Quero"), null, false))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(comanda.getStatus()).isEqualTo(StatusComanda.FECHADA);
        verifyNoInteractions(movimentacaoService);
    }

    @Test
    void cancelarComandaAbertaNaoMexeNoEstoque() {
        when(comandaRepository.findDetalhadaById(100L)).thenReturn(Optional.of(comanda));

        var resp = service.cancelar(100L, new CancelarComandaRequest("Aberta por engano"), null, false);

        assertThat(resp.status()).isEqualTo(StatusComanda.CANCELADA);
        assertThat(resp.estornada()).isFalse();
        verifyNoInteractions(movimentacaoService);
        verify(produtoRepository, never()).findByIdParaAtualizacao(anyLong());
    }

    private void fecharComanda() {
        when(comandaRepository.findDetalhadaById(100L)).thenReturn(Optional.of(comanda));
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(cerveja));
        when(produtoRepository.findByIdParaAtualizacao(2L)).thenReturn(Optional.of(porcao));
        service.fechar(100L, new FecharComandaRequest(false, null, null,
                List.of(new PagamentoRequest(FormaPagamento.PIX, new BigDecimal("102.00")))), null);
    }

    @Test
    void naoAbreNumeroQueJaEstaAberto() {
        when(comandaRepository.existsByNumeroAndStatus(8, StatusComanda.ABERTA)).thenReturn(true);

        assertThatThrownBy(() -> service.abrir(new ComandaRequest(8, null, null, null), 1L))
                .isInstanceOf(ConflitoException.class)
                .hasMessageContaining("já está aberta");
        verify(comandaRepository, never()).saveAndFlush(any());
    }

    private static Produto produto(Long id, String nome, String precoVenda, int saldo) {
        Produto p = new Produto("SKU-" + id, nome);
        p.atualizarDados("SKU-" + id, nome, null, UnidadeMedida.UN, BigDecimal.ONE, new BigDecimal(precoVenda),
                0, null, null);
        p.aplicarMovimentacao(TipoMovimentacao.ENTRADA, saldo);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }
}

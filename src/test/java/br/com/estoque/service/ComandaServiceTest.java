package br.com.estoque.service;

import br.com.estoque.domain.*;
import br.com.estoque.dto.ComandaDtos.CancelarComandaRequest;
import br.com.estoque.dto.ComandaDtos.ComandaRequest;
import br.com.estoque.dto.ComandaDtos.FecharComandaRequest;
import br.com.estoque.dto.ComandaDtos.ItemVendaRequest;
import br.com.estoque.dto.ComandaDtos.PagamentoRequest;
import br.com.estoque.dto.ComandaDtos.VendaBalcaoRequest;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.ComandaRepository;
import br.com.estoque.repository.GarcomRepository;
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
    private GarcomRepository garcomRepository;
    @Mock
    private MovimentacaoService movimentacaoService;
    @Mock
    private EntityManager entityManager;

    private ComandaService service;
    private Garcom garcom;
    private Comanda comanda;
    private Produto cerveja;
    private Produto porcao;

    @BeforeEach
    void setUp() {
        service = new ComandaService(comandaRepository, produtoRepository, usuarioRepository, garcomRepository,
                movimentacaoService, entityManager, "America/Sao_Paulo");
        garcom = garcom(7L, "Ana");
        cerveja = produto(1L, "Cerveja long neck", "12.00", 10);
        porcao = produto(2L, "Porção de fritas", "30.00", 3);
        comanda = new Comanda(8, "12", null, null, garcom, null);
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
    void fecharGravaOCustoDaEpocaEReajusteNaoAltera() {
        cerveja.atualizarCusto(new BigDecimal("5.00")); // reajuste com a comanda aberta: vale o do fechamento
        fecharComanda();
        cerveja.atualizarCusto(new BigDecimal("9.00"));

        ComandaItem item = comanda.itensAtivos().get(0);
        assertThat(item.getProduto()).isSameAs(cerveja);
        assertThat(item.getCustoUnitario()).isEqualByComparingTo("5.00");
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
    void vendaDeBalcaoJaSaiFechadaEBaixaOEstoque() {
        when(comandaRepository.proximoNumeroBalcao()).thenReturn(15L);
        when(produtoRepository.findById(1L)).thenReturn(Optional.of(cerveja));
        when(produtoRepository.findById(2L)).thenReturn(Optional.of(porcao));
        when(comandaRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Comanda salva = inv.getArgument(0);
            ReflectionTestUtils.setField(salva, "id", 200L);
            return salva;
        });
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(cerveja));
        when(produtoRepository.findByIdParaAtualizacao(2L)).thenReturn(Optional.of(porcao));

        // cerveja aparece duas vezes: vira uma linha só, com 3
        var req = new VendaBalcaoRequest(List.of(new ItemVendaRequest(1L, 2), new ItemVendaRequest(2L, 1),
                new ItemVendaRequest(1L, 1)), "Ana", null,
                List.of(new PagamentoRequest(FormaPagamento.DINHEIRO, new BigDecimal("70.00"))));
        var resp = service.venderBalcao(req, null);

        assertThat(resp.tipo()).isEqualTo(TipoComanda.BALCAO);
        assertThat(resp.numero()).isEqualTo(15);
        assertThat(resp.status()).isEqualTo(StatusComanda.FECHADA);
        assertThat(resp.taxaServico()).isEqualByComparingTo("0");
        assertThat(resp.total()).isEqualByComparingTo("66.00");
        assertThat(resp.troco()).isEqualByComparingTo("4.00");
        assertThat(resp.itens()).hasSize(2);
        verify(movimentacaoService).registrar(eq(cerveja), eq(TipoMovimentacao.SAIDA), eq(3), isNull(),
                eq("Balcão 15"), contains("balcão nº 15"));
        verify(movimentacaoService).registrar(eq(porcao), eq(TipoMovimentacao.SAIDA), eq(1), isNull(),
                eq("Balcão 15"), anyString());
    }

    @Test
    void vendaDeBalcaoSemEstoqueEhRecusada() {
        when(comandaRepository.proximoNumeroBalcao()).thenReturn(16L);
        when(produtoRepository.findById(2L)).thenReturn(Optional.of(porcao));
        when(comandaRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(produtoRepository.findByIdParaAtualizacao(2L)).thenReturn(Optional.of(porcao));

        var req = new VendaBalcaoRequest(List.of(new ItemVendaRequest(2L, 5)), null, null,
                List.of(new PagamentoRequest(FormaPagamento.PIX, new BigDecimal("150.00"))));

        assertThatThrownBy(() -> service.venderBalcao(req, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("concluir a venda de balcão")
                .hasMessageContaining("Estoque insuficiente");
        verifyNoInteractions(movimentacaoService);
    }

    @Test
    void naoAbreNumeroQueJaEstaAberto() {
        when(comandaRepository.existsByNumeroAndStatus(8, StatusComanda.ABERTA)).thenReturn(true);

        assertThatThrownBy(() -> service.abrir(new ComandaRequest(8, null, null, null, 7L), 1L, true))
                .isInstanceOf(ConflitoException.class)
                .hasMessageContaining("já está aberta");
        verify(comandaRepository, never()).saveAndFlush(any());
    }

    @Test
    void naoAbreComGarcomInativo() {
        garcom.inativar();
        when(garcomRepository.findById(7L)).thenReturn(Optional.of(garcom));

        assertThatThrownBy(() -> service.abrir(new ComandaRequest(9, null, null, null, 7L), 1L, true))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("inativo");
        verify(comandaRepository, never()).saveAndFlush(any());
    }

    @Test
    void edicaoMantemGarcomInativadoDuranteOAtendimentoMasNaoAceitaOutroInativo() {
        garcom.inativar();
        Garcom outro = garcom(9L, "Bia");
        outro.inativar();
        when(comandaRepository.findDetalhadaById(100L)).thenReturn(Optional.of(comanda));
        when(garcomRepository.findById(9L)).thenReturn(Optional.of(outro));

        assertThat(service.atualizar(100L, new ComandaRequest(8, "3", null, null, 7L), true).garcom().nome())
                .isEqualTo("Ana");
        assertThatThrownBy(() -> service.atualizar(100L, new ComandaRequest(8, "3", null, null, 9L), true))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("Bia");
    }

    @Test
    void garcomAbreSempreNoProprioNome() {
        Usuario login = new Usuario("Ana", "ana@estoque.local", PerfisTeste.OPERADOR);
        login.ligarGarcom(garcom);
        when(usuarioRepository.findById(5L)).thenReturn(Optional.of(login));
        when(garcomRepository.findById(7L)).thenReturn(Optional.of(garcom));
        when(comandaRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        // Mesmo pedindo outro garçom
        assertThat(service.abrir(new ComandaRequest(9, null, null, null, 9L), 5L, false).garcom().id()).isEqualTo(7L);

        garcom.inativar();
        assertThatThrownBy(() -> service.abrir(new ComandaRequest(10, null, null, null, null), 5L, false))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("inativo");
    }

    @Test
    void semGarcomLigadoAoLoginNaoAbre() {
        when(usuarioRepository.findById(5L))
                .thenReturn(Optional.of(new Usuario("Ana", "ana@estoque.local", PerfisTeste.OPERADOR)));
        assertThatThrownBy(() -> service.abrir(new ComandaRequest(9, null, null, null, 7L), 5L, false))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("não está ligado");
        verify(comandaRepository, never()).saveAndFlush(any());
    }

    @Test
    void quemEscolheOGarcomPrecisaInformar() {
        assertThatThrownBy(() -> service.abrir(new ComandaRequest(9, null, null, null, null), 1L, true))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("obrigatório");
    }

    @Test
    void garcomNaoTrocaOGarcomDaComanda() {
        when(comandaRepository.findDetalhadaById(100L)).thenReturn(Optional.of(comanda));
        var resp = service.atualizar(100L, new ComandaRequest(8, "4", null, null, 9L), false);
        assertThat(resp.mesa()).isEqualTo("4");
        assertThat(resp.garcom().id()).isEqualTo(7L);
    }

    @Test
    void fecharGravaAComissaoDoGarcom() {
        fecharComanda(); // sem taxa de serviço

        assertThat(comanda.getComissaoPercentual()).isEqualByComparingTo("10");
        assertThat(comanda.getComissaoValor()).isEqualByComparingTo("0");
        assertThat(comanda.getComissaoNaoRecebida()).isEqualByComparingTo("10.20");
    }

    private static Garcom garcom(Long id, String nome) {
        Garcom g = new Garcom(nome, Turno.NOITE);
        ReflectionTestUtils.setField(g, "id", id);
        return g;
    }

    private static Produto produto(Long id, String nome, String precoVenda, int saldo) {
        Produto p = new Produto("SKU-" + id, nome);
        p.atualizarDados("SKU-" + id, nome, null, UnidadeMedida.UN, BigDecimal.ONE, new BigDecimal(precoVenda),
                0, null);
        p.aplicarMovimentacao(TipoMovimentacao.ENTRADA, saldo);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }
}

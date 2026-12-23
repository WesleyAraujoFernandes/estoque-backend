package br.com.estoque.service;

import br.com.estoque.domain.Fornecedor;
import br.com.estoque.domain.Movimentacao;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.dto.MovimentacaoDtos.CompraRequest;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoRequest;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.MovimentacaoRepository;
import br.com.estoque.repository.ProdutoRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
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
    @Mock
    private FornecedorService fornecedorService;
    @Mock
    private UsuarioRepository usuarioRepository;

    private MovimentacaoService service;
    private Produto produto;

    @BeforeEach
    void setUp() {
        service = new MovimentacaoService(movimentacaoRepository, produtoRepository, alertaService, fornecedorService,
                usuarioRepository,
                "America/Sao_Paulo");
        produto = new Produto("SKU-1", "Caneta azul");
        produto.aplicarMovimentacao(TipoMovimentacao.ENTRADA, 10);
    }

    @Test
    void registraSaidaComSaldos() {
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> inv.getArgument(0));

        var resp = service.movimentar(new MovimentacaoRequest(1L, TipoMovimentacao.SAIDA, 3, null, "NF 123", null, null));

        assertThat(resp.saldoAnterior()).isEqualTo(10);
        assertThat(resp.saldoPosterior()).isEqualTo(7);
        assertThat(produto.getQuantidade()).isEqualTo(7);
        verify(alertaService).sincronizar(produto);
    }

    @Test
    void entradaComCustoAtualizaPrecoDeCusto() {
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> inv.getArgument(0));

        service.movimentar(new MovimentacaoRequest(1L, TipoMovimentacao.ENTRADA, 5, new BigDecimal("2.50"), null, null, null));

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
    void compraGuardaOFornecedorEAtualizaOPrecoDoCadastroEOCusto() {
        Fornecedor atacado = fornecedor(7L, "Atacado A");
        produto.definirFornecedores(List.of(new Produto.Oferta(atacado, new BigDecimal("36.00"), 12)));
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        when(fornecedorService.obter(7L)).thenReturn(atacado);
        when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> inv.getArgument(0));

        var resp = service.movimentar(compra(TipoMovimentacao.ENTRADA, 24, null, "37.90", 12));

        assertThat(resp.fornecedorNome()).isEqualTo("Atacado A");
        assertThat(resp.precoEmbalagem()).isEqualByComparingTo("37.90");
        assertThat(resp.unidadesPorEmbalagem()).isEqualTo(12);
        assertThat(resp.custoUnitario()).isEqualByComparingTo("3.16");
        assertThat(resp.saldoPosterior()).isEqualTo(34);
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("3.16");
        assertThat(produto.getFornecedoresPorPreco()).singleElement()
                .satisfies(pf -> assertThat(pf.getPrecoEmbalagem()).isEqualByComparingTo("37.90"));
    }

    @Test
    void compraDeFornecedorNovoOIncluiNoProduto() {
        Fornecedor novo = fornecedor(8L, "Bebidas B");
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        when(fornecedorService.obter(7L)).thenReturn(novo);
        when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> inv.getArgument(0));

        service.movimentar(compra(TipoMovimentacao.ENTRADA, 24, null, "70.00", 24));

        assertThat(produto.getFornecedoresPorPreco()).singleElement()
                .satisfies(pf -> assertThat(pf.getFornecedor()).isSameAs(novo));
    }

    @Test
    void compraInvalidaNaoMudaNada() {
        Fornecedor inativo = fornecedor(7L, "Atacado A");
        inativo.inativar();
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        when(fornecedorService.obter(7L)).thenReturn(inativo);

        recusa(compra(TipoMovimentacao.SAIDA, 5, null, "5.00", 1), "só pode ser informado em entradas");
        recusa(compra(TipoMovimentacao.ENTRADA, 5, "1.00", "5.00", 1), "calculado");
        recusa(compra(TipoMovimentacao.ENTRADA, 13, null, "36.00", 12), "embalagens inteiras de 12");
        recusa(compra(TipoMovimentacao.ENTRADA, 12, null, "36.00", 12), "inativo");

        assertThat(produto.getQuantidade()).isEqualTo(10);
        assertThat(produto.getFornecedoresPorPreco()).isEmpty();
        verify(movimentacaoRepository, never()).save(any());
    }

    @Test
    void cancelarCompraEstornaOSaldoEDesfazCustoEPreco() {
        var a = comprasDe("36.00", "48.00");
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("4.00");

        var r = service.cancelarCompra(2L, " Lançada errada ", 9L);

        assertThat(r.saldoAnterior()).isEqualTo(34);
        assertThat(r.saldoPosterior()).isEqualTo(22);
        assertThat(r.custoRestaurado()).isEqualByComparingTo("3.00");
        assertThat(r.precoFornecedorRestaurado()).isTrue();
        assertThat(r.conferirPrecos()).isFalse();
        assertThat(produto.getOferta(7L).precoEmbalagem()).isEqualByComparingTo("36.00");
        assertThat(a.get(1).isCancelada()).isTrue();
        assertThat(a.getLast().getTipo()).isEqualTo(TipoMovimentacao.SAIDA);
        assertThat(a.getLast().getObservacao()).isEqualTo("Cancelamento da compra nº 2: Lançada errada");
        recusaCancelar(2L, "já foi cancelada");
    }

    @Test
    void cancelarCompraAntigaMantemOPrecoDaMaisNova() {
        comprasDe("36.00", "48.00");

        var r = service.cancelarCompra(1L, "Erro", 9L);

        assertThat(r.custoRestaurado()).isNull();
        assertThat(r.precoFornecedorRestaurado()).isFalse();
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("4.00");
        assertThat(produto.getOferta(7L).precoEmbalagem()).isEqualByComparingTo("48.00");
    }

    @ParameterizedTest
    @CsvSource({"1,2", "2,1"})
    void cancelarAsDuasVoltaAoQueHaviaAntesDaPrimeiraEmQualquerOrdem(Long primeira, Long segunda) {
        produto.atualizarCusto(new BigDecimal("2.50"));
        comprasDe("36.00", "48.00");

        service.cancelarCompra(primeira, "Erro", 9L);
        service.cancelarCompra(segunda, "Erro", 9L);

        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("2.50");
        assertThat(produto.getOferta(7L)).as("fornecedor veio com a compra").isNull();
        assertThat(produto.getQuantidade()).isEqualTo(10);
    }

    @Test
    void cancelarNaoMexeNoQueFoiMudadoDepoisNoCadastro() {
        comprasDe("36.00", "48.00");
        produto.atualizarCusto(new BigDecimal("4.50"));
        produto.definirFornecedores(List.of(new Produto.Oferta(produto.getOferta(7L).fornecedor(), new BigDecimal("50"), 12)));

        var r = service.cancelarCompra(2L, "Erro", 9L);

        assertThat(r.custoRestaurado()).isNull();
        assertThat(r.conferirPrecos()).isFalse();
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("4.50");
        assertThat(produto.getOferta(7L).precoEmbalagem()).isEqualByComparingTo("50");
    }

    @Test
    void compraSemValoresAnterioresPedeConferencia() {
        var lista = comprasDe("48.00");
        ReflectionTestUtils.setField(lista.getFirst(), "custoAnterior", null);

        var r = service.cancelarCompra(1L, "Erro", 9L);

        assertThat(r.conferirPrecos()).isTrue();
        assertThat(r.custoRestaurado()).isNull();
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("4.00");
    }

    @Test
    void depoisDeCancelarUmaCompraSemValoresAnterioresVoltaAoQueEstavaNoCadastro() {
        var lista = comprasDe("48.00");
        ReflectionTestUtils.setField(lista.getFirst(), "custoAnterior", null);
        service.cancelarCompra(1L, "Erro", 9L);
        service.movimentar(compra(TipoMovimentacao.ENTRADA, 12, null, "60.00", 12));

        var r = service.cancelarCompra(3L, "Erro", 9L);

        assertThat(r.conferirPrecos()).isFalse();
        assertThat(produto.getPrecoCusto()).isEqualByComparingTo("4.00");
        assertThat(produto.getOferta(7L).precoEmbalagem()).isEqualByComparingTo("48.00");
    }

    @Test
    void naoCancelaSemSaldoNemOQueNaoECompra() {
        var lista = comprasDe("48.00");
        produto.aplicarMovimentacao(TipoMovimentacao.SAIDA, 15);
        recusaCancelar(1L, "o saldo é 7");

        lista.add(service.registrar(produto, TipoMovimentacao.ENTRADA, 5, null, null, "Devolução"));
        recusaCancelar(2L, "Só compras");
        assertThat(produto.getQuantidade()).isEqualTo(12);
    }

    /** Compras de 12 unidades do fornecedor 7, com ids 1, 2...; a lista recebe também os estornos. */
    private List<Movimentacao> comprasDe(String... precos) {
        List<Movimentacao> gravadas = new ArrayList<>();
        Fornecedor atacado = fornecedor(7L, "Atacado A");
        ReflectionTestUtils.setField(produto, "id", 1L);
        lenient().when(fornecedorService.obter(7L)).thenReturn(atacado);
        lenient().when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));
        lenient().when(movimentacaoRepository.save(any(Movimentacao.class))).thenAnswer(inv -> {
            Movimentacao m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", gravadas.size() + 1L);
            gravadas.add(m);
            return m;
        });
        lenient().when(movimentacaoRepository.buscarProdutoId(any())).thenReturn(Optional.of(1L));
        lenient().when(movimentacaoRepository.findById(any()))
                .thenAnswer(inv -> Optional.of(gravadas.get((int) (inv.<Long>getArgument(0) - 1))));
        lenient().when(movimentacaoRepository.findByProdutoIdAndCustoUnitarioIsNotNullOrderByIdDesc(1L))
                .thenAnswer(inv -> gravadas.reversed().stream().filter(m -> m.getCustoUnitario() != null).toList());
        for (String preco : precos) {
            service.movimentar(compra(TipoMovimentacao.ENTRADA, 12, null, preco, 12));
        }
        return gravadas;
    }

    private void recusaCancelar(Long id, String mensagem) {
        assertThatThrownBy(() -> service.cancelarCompra(id, "Erro", 9L))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining(mensagem);
    }

    private void recusa(MovimentacaoRequest req, String mensagem) {
        assertThatThrownBy(() -> service.movimentar(req))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining(mensagem);
    }

    private static MovimentacaoRequest compra(TipoMovimentacao tipo, int quantidade, String custo, String preco,
            int unidades) {
        return new MovimentacaoRequest(1L, tipo, quantidade, custo == null ? null : new BigDecimal(custo), null, null,
                new CompraRequest(7L, new BigDecimal(preco), unidades));
    }

    private static Fornecedor fornecedor(Long id, String nome) {
        Fornecedor f = new Fornecedor(nome, null, null, null, null);
        ReflectionTestUtils.setField(f, "id", id);
        return f;
    }

    @Test
    void ajusteExigeObservacao() {
        when(produtoRepository.findByIdParaAtualizacao(1L)).thenReturn(Optional.of(produto));

        assertThatThrownBy(() -> service.movimentar(
                new MovimentacaoRequest(1L, TipoMovimentacao.AJUSTE, 8, null, null, " ", null)))
                .isInstanceOf(RegraNegocioException.class);
        verify(movimentacaoRepository, never()).save(any());
    }

    @Test
    void produtoInexistenteRetorna404() {
        when(produtoRepository.findByIdParaAtualizacao(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.movimentar(
                new MovimentacaoRequest(99L, TipoMovimentacao.ENTRADA, 1, null, null, null, null)))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }
}

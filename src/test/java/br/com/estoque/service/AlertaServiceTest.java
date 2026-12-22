package br.com.estoque.service;

import br.com.estoque.domain.Alerta;
import br.com.estoque.domain.AlertaUsuario;
import br.com.estoque.domain.ImportanciaAlerta;
import br.com.estoque.domain.PeriodicidadeAlerta;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.domain.UnidadeMedida;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.AlertaRepository;
import br.com.estoque.repository.AlertaUsuarioRepository;
import br.com.estoque.repository.ProdutoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlertaServiceTest {

    @Mock
    private AlertaRepository alertaRepository;
    @Mock
    private AlertaUsuarioRepository marcacaoRepository;
    @Mock
    private ProdutoRepository produtoRepository;

    private AlertaService service;

    @BeforeEach
    void setUp() {
        service = new AlertaService(alertaRepository, marcacaoRepository, produtoRepository, "America/Sao_Paulo");
    }

    @Test
    void criaAlertaSoQuandoOSaldoChegaPerto() {
        when(alertaRepository.findByProdutoId(1L)).thenReturn(Optional.empty());

        service.sincronizar(produto(1L, 16));
        verify(alertaRepository, never()).save(any());

        service.sincronizar(produto(1L, 5));
        ArgumentCaptor<Alerta> salvo = ArgumentCaptor.forClass(Alerta.class);
        verify(alertaRepository).save(salvo.capture());
        assertThat(salvo.getValue().getImportancia()).isEqualTo(ImportanciaAlerta.ALTA);
        assertThat(salvo.getValue().getPeriodicidade()).isEqualTo(PeriodicidadeAlerta.A_CADA_LOGIN);
    }

    @Test
    void pioraApagaOsDescartesEMelhoraNao() {
        Produto p = produto(1L, 8);
        Alerta alerta = alerta(9L, p, ImportanciaAlerta.MEDIA);
        when(alertaRepository.findByProdutoId(1L)).thenReturn(Optional.of(alerta));

        p.aplicarMovimentacao(TipoMovimentacao.AJUSTE, 12);
        service.sincronizar(p);
        verify(marcacaoRepository, never()).limpar(anyLong());

        p.aplicarMovimentacao(TipoMovimentacao.AJUSTE, 2);
        service.sincronizar(p);
        verify(marcacaoRepository).limpar(9L);
    }

    @Test
    void conferenciaInicialTravaOsProdutosAntesDeLerOsAlertas() {
        Produto semAlerta = produto(1L, 5);
        Produto reposto = produto(2L, 30);
        Alerta aberto = alerta(9L, reposto, ImportanciaAlerta.MEDIA);
        when(produtoRepository.findAllParaAtualizacao()).thenReturn(List.of(semAlerta, reposto));
        when(alertaRepository.findAll()).thenReturn(List.of(aberto));

        service.sincronizarTodos();

        var ordem = inOrder(produtoRepository, alertaRepository);
        ordem.verify(produtoRepository).findAllParaAtualizacao();
        ordem.verify(alertaRepository).findAll();
        verify(alertaRepository).save(any());
        assertThat(aberto.isAberto()).isFalse();
    }

    @Test
    void inativarOProdutoEncerraOAlerta() {
        Produto p = produto(1L, 0);
        Alerta alerta = alerta(9L, p, ImportanciaAlerta.ALTA);
        when(alertaRepository.findByProdutoId(1L)).thenReturn(Optional.of(alerta));

        p.inativar();
        service.sincronizar(p);

        assertThat(alerta.isAberto()).isFalse();
    }

    @Test
    void pendentesRespeitamAPeriodicidade() {
        Alerta sempre = alerta(1L, produto(1L, 0), ImportanciaAlerta.ALTA);
        Alerta diario = alerta(2L, produto(2L, 6), ImportanciaAlerta.MEDIA);
        diario.configurar(true, PeriodicidadeAlerta.DIARIA);
        OffsetDateTime agora = OffsetDateTime.now();
        when(alertaRepository.findNaoDescartados(7L)).thenReturn(List.of(sempre, diario));
        when(marcacaoRepository.findByUsuarioIdAndAlertaIdIn(7L, List.of(1L, 2L))).thenReturn(List.of(
                new AlertaUsuario(1L, 7L, agora, null), new AlertaUsuario(2L, 7L, agora, null)));

        var pendentes = service.pendentes(7L);

        assertThat(pendentes).singleElement().satisfies(a -> {
            assertThat(a.nome()).isEqualTo("Sem estoque: Suco");
            assertThat(a.descricao()).isEqualTo("O produto acabou. O mínimo é 10 UN.");
        });
    }

    @Test
    void naoRestauraAlertaResolvido() {
        Alerta alerta = alerta(9L, produto(1L, 30), ImportanciaAlerta.MEDIA);
        alerta.atualizar(null, OffsetDateTime.now());
        when(alertaRepository.findWithProdutoById(9L)).thenReturn(Optional.of(alerta));

        assertThatThrownBy(() -> service.restaurar(9L, 7L)).isInstanceOf(RegraNegocioException.class);
    }

    private static Produto produto(Long id, int saldo) {
        Produto p = new Produto("SKU-" + id, "Suco");
        p.atualizarDados("SKU-" + id, "Suco", null, UnidadeMedida.UN, BigDecimal.ONE, BigDecimal.TEN, 10, null, null);
        p.aplicarMovimentacao(TipoMovimentacao.AJUSTE, saldo);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static Alerta alerta(Long id, Produto p, ImportanciaAlerta importancia) {
        Alerta a = new Alerta(p, importancia, OffsetDateTime.now());
        ReflectionTestUtils.setField(a, "id", id);
        return a;
    }
}

package br.com.estoque.service;

import br.com.estoque.domain.Comanda;
import br.com.estoque.domain.DiaSemana;
import br.com.estoque.domain.FormaPagamento;
import br.com.estoque.domain.Garcom;
import br.com.estoque.domain.GarcomDesconto;
import br.com.estoque.domain.MotivoDesconto;
import br.com.estoque.domain.PerfisTeste;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.StatusComanda;
import br.com.estoque.domain.Turno;
import br.com.estoque.domain.UnidadeMedida;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.GarcomDtos.DescontoRequest;
import br.com.estoque.dto.GarcomDtos.GarcomRequest;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.ComandaRepository;
import br.com.estoque.repository.GarcomDescontoRepository;
import br.com.estoque.repository.GarcomRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GarcomServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    @Mock
    private GarcomRepository garcomRepository;
    @Mock
    private GarcomDescontoRepository descontoRepository;
    @Mock
    private ComandaRepository comandaRepository;
    @Mock
    private UsuarioRepository usuarioRepository;

    private GarcomService service;
    private final Usuario gerente = new Usuario("Gerente", "g@estoque.local", PerfisTeste.GERENTE);

    @BeforeEach
    void setUp() {
        service = new GarcomService(garcomRepository, descontoRepository, comandaRepository, usuarioRepository,
                ZONA.getId());
    }

    @Test
    void meuExtratoEhSoODoGarcomDoLogin() {
        Garcom ana = new Garcom("Ana", Turno.NOITE);
        ReflectionTestUtils.setField(ana, "id", 7L);
        Usuario login = new Usuario("Ana", "ana@estoque.local", PerfisTeste.OPERADOR);
        when(usuarioRepository.findById(5L)).thenReturn(Optional.of(login));
        assertThatThrownBy(() -> service.meuExtrato(5L, null))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("não está ligado");

        login.ligarGarcom(ana);
        when(garcomRepository.findById(7L)).thenReturn(Optional.of(ana));
        service.meuExtrato(5L, YearMonth.of(2026, 11));
        verify(comandaRepository).findByGarcomIdAndStatusAndComissaoDataBetweenOrderByComissaoDataAscIdAsc(
                7L, StatusComanda.FECHADA, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
    }

    @Test
    void semComissaoInformadaUsaDezPorCento() {
        when(garcomRepository.save(any())).then(returnsFirstArg());

        var g = service.criar(req(null, null, null));

        assertThat(g.nome()).isEqualTo("Ana");
        assertThat(g.comissaoPadrao()).isEqualByComparingTo("10");
        assertThat(g.comissoesPorTurno()).isEmpty();
        assertThat(g.diasTrabalho()).containsExactly(DiaSemana.SEX, DiaSemana.SAB);
    }

    @Test
    void edicaoTrocaAsComissoesPropriasEOsDias() {
        Garcom g = new Garcom("Ana", Turno.NOITE);
        g.definirDiasEComissoes(Set.of(DiaSemana.SEG, DiaSemana.SEX), null, Map.of(Turno.MANHA, BigDecimal.ONE),
                Map.of(DiaSemana.SEG, BigDecimal.TWO));
        when(garcomRepository.findById(1L)).thenReturn(Optional.of(g));

        var r = service.atualizar(1L, req(new BigDecimal("8"), Map.of(Turno.NOITE, new BigDecimal("12.5")),
                Map.of(DiaSemana.SAB, new BigDecimal("15"))));

        assertThat(r.comissaoPadrao()).isEqualByComparingTo("8");
        assertThat(r.comissoesPorTurno()).containsOnlyKeys(Turno.NOITE);
        assertThat(r.comissoesPorDia()).containsOnlyKeys(DiaSemana.SAB);
        assertThat(r.diasTrabalho()).containsExactly(DiaSemana.SEX, DiaSemana.SAB);
    }

    @Test
    void naoAceitaComissaoDeDiaQueNaoTrabalha() {
        assertThatThrownBy(() -> service.criar(req(null, null, Map.of(DiaSemana.DOM, BigDecimal.TEN))))
                .isInstanceOf(RegraNegocioException.class);
        verify(garcomRepository, never()).save(any());
    }

    @Test
    void descontoSemDataFicaComADeHojeEGuardaQuemLancou() {
        when(garcomRepository.findById(1L)).thenReturn(Optional.of(new Garcom("Ana", Turno.NOITE)));
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(gerente));
        when(descontoRepository.save(any())).then(returnsFirstArg());

        var d = service.lancarDesconto(1L, desconto(null), 2L);

        assertThat(d.data()).isEqualTo(LocalDate.now(ZONA));
        assertThat(d.lancadoPor()).isEqualTo("Gerente");
        assertThat(d.descricao()).isEqualTo("Duas taças");
    }

    @Test
    void naoAceitaDescontoComDataFutura() {
        when(garcomRepository.findById(1L)).thenReturn(Optional.of(new Garcom("Ana", Turno.NOITE)));

        assertThatThrownBy(() -> service.lancarDesconto(1L, desconto(LocalDate.now(ZONA).plusDays(1)), 2L))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("futura");
        verify(descontoRepository, never()).save(any());
    }

    @Test
    void descontoSoPodeSerCanceladoUmaVez() {
        GarcomDesconto d = new GarcomDesconto(new Garcom("Ana", Turno.NOITE), MotivoDesconto.OUTRO, "Vale",
                BigDecimal.TEN, LocalDate.now(ZONA), gerente);
        when(descontoRepository.findByIdAndGarcomId(5L, 1L)).thenReturn(Optional.of(d));
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(gerente));

        assertThat(service.cancelarDesconto(1L, 5L, 2L).canceladoPor()).isEqualTo("Gerente");
        assertThatThrownBy(() -> service.cancelarDesconto(1L, 5L, 2L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void extratoSomaSalarioEComissoesETiraOsDescontos() {
        Garcom g = new Garcom("Ana", Turno.NOITE);
        g.atualizarDados("Ana", Turno.NOITE, new BigDecimal("1500"), YearMonth.of(2026, 1));
        g.atualizarDados("Ana", Turno.NOITE, new BigDecimal("1800"), YearMonth.of(2026, 3)); // reajuste depois
        YearMonth mes = YearMonth.of(2026, 2);
        LocalDate inicio = LocalDate.of(2026, 2, 1);
        LocalDate fim = LocalDate.of(2026, 2, 28);
        when(garcomRepository.findById(1L)).thenReturn(Optional.of(g));
        when(comandaRepository.findByGarcomIdAndStatusAndComissaoDataBetweenOrderByComissaoDataAscIdAsc(
                1L, StatusComanda.FECHADA, inicio, fim)).thenReturn(List.of(fechada(g, true), fechada(g, false)));
        when(descontoRepository.findByGarcomIdAndCanceladoEmIsNullAndDataBetweenOrderByDataAscIdAsc(1L, inicio, fim))
                .thenReturn(List.of(new GarcomDesconto(g, MotivoDesconto.OUTRO, "Vale", new BigDecimal("40"),
                        inicio, gerente)));

        var e = service.extrato(1L, mes);

        assertThat(e.salarioFixo()).isEqualByComparingTo("1500");
        assertThat(e.totalComissoes()).isEqualByComparingTo("20");
        assertThat(e.totalNaoRecebido()).isEqualByComparingTo("20");
        assertThat(e.totalDescontos()).isEqualByComparingTo("40");
        assertThat(e.totalReceber()).isEqualByComparingTo("1480");
        assertThat(e.comissoes()).hasSize(2);
    }

    @Test
    void reajusteDeSalarioValeDoMesEmDiante() {
        Garcom g = new Garcom("Ana", Turno.NOITE);
        g.atualizarDados("Ana", Turno.NOITE, new BigDecimal("1500"), YearMonth.of(2026, 1));
        g.atualizarDados("Ana", Turno.NOITE, new BigDecimal("1800"), YearMonth.of(2026, 3));
        g.atualizarDados("Ana", Turno.NOITE, null, YearMonth.of(2026, 5));

        assertThat(g.salarioEm(YearMonth.of(2025, 12))).isEqualByComparingTo("0"); // antes do cadastro
        assertThat(g.salarioEm(YearMonth.of(2026, 1))).isEqualByComparingTo("1500");
        assertThat(g.salarioEm(YearMonth.of(2026, 2))).isEqualByComparingTo("1500");
        assertThat(g.salarioEm(YearMonth.of(2026, 3))).isEqualByComparingTo("1800");
        assertThat(g.salarioEm(YearMonth.of(2026, 5))).isEqualByComparingTo("0");
    }

    @Test
    void naoHaExtratoDeMesFuturo() {
        when(garcomRepository.findById(1L)).thenReturn(Optional.of(new Garcom("Ana", Turno.NOITE)));

        assertThatThrownBy(() -> service.extrato(1L, YearMonth.now(ZONA).plusMonths(1)))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("futuro");
    }

    /** Comanda de R$ 200. */
    private static Comanda fechada(Garcom g, boolean taxa) {
        Produto p = new Produto("SKU", "Prato");
        p.atualizarDados("SKU", "Prato", null, UnidadeMedida.UN, BigDecimal.ONE, new BigDecimal("200"), 0, null);
        Comanda c = new Comanda(1, null, null, null, g, null);
        c.lancarItem(p, 1, null, null);
        c.fechar(taxa, null, null,
                List.of(new Comanda.Pagamento(FormaPagamento.PIX, new BigDecimal(taxa ? "220" : "200"))), null);
        c.registrarComissao(ZONA);
        return c;
    }

    private static GarcomRequest req(BigDecimal padrao, Map<Turno, BigDecimal> porTurno,
                                     Map<DiaSemana, BigDecimal> porDia) {
        return new GarcomRequest(" Ana ", Turno.NOITE, padrao, porTurno, Set.of(DiaSemana.SAB, DiaSemana.SEX), porDia,
                new BigDecimal("1500"));
    }

    private static DescontoRequest desconto(LocalDate data) {
        return new DescontoRequest(MotivoDesconto.QUEBRA_UTENSILIO, " Duas taças ", new BigDecimal("40"), data);
    }
}

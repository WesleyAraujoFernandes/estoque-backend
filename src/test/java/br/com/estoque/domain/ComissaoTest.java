package br.com.estoque.domain;

import br.com.estoque.domain.Comanda.Pagamento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ComissaoTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    /** 18/12/2026 é sexta-feira. Horários em UTC: 3 horas a mais que em São Paulo. */
    @ParameterizedTest
    @CsvSource({
            "2026-12-18T08:59:59Z, NOITE, 2026-12-17, QUI",
            "2026-12-18T09:00:00Z, MANHA, 2026-12-18, SEX",
            "2026-12-18T14:59:59Z, MANHA, 2026-12-18, SEX",
            "2026-12-18T15:00:00Z, TARDE, 2026-12-18, SEX",
            "2026-12-18T20:59:59Z, TARDE, 2026-12-18, SEX",
            "2026-12-18T21:00:00Z, NOITE, 2026-12-18, SEX",
            "2026-12-19T04:00:00Z, NOITE, 2026-12-18, SEX",
            "2027-01-01T05:00:00Z, NOITE, 2026-12-31, QUI"
    })
    void turnoEDiaDeCadaHorario(OffsetDateTime momento, Turno turno, LocalDate data, DiaSemana dia) {
        TurnoTrabalho t = TurnoTrabalho.em(momento, ZONA);

        assertThat(t).isEqualTo(new TurnoTrabalho(turno, data));
        assertThat(t.dia()).isEqualTo(dia);
    }

    @ParameterizedTest
    @CsvSource({"MANHA, 2026-12-17, 10", "NOITE, 2026-12-17, 12", "MANHA, 2026-12-18, 8",
            "NOITE, 2026-12-18, 12", "NOITE, 2026-12-19, 15"})
    void valeAMaiorEntreTurnoEDiaESemNenhumaAPadrao(Turno turno, LocalDate data, BigDecimal esperada) {
        assertThat(garcom().comissaoEm(new TurnoTrabalho(turno, data))).isEqualByComparingTo(esperada);
    }

    @Test
    void usaOTurnoDaAberturaEIgnoraODescontoAoCliente() {
        Comanda c = comanda("2026-12-20T02:30:00Z"); // sábado, 23h30

        c.fechar(true, new BigDecimal("20"), null, pix("90"), null);
        c.registrarComissao(ZONA);

        assertThat(c.getComissaoTurno()).isEqualTo(Turno.NOITE);
        assertThat(c.getComissaoData()).isEqualTo("2026-12-19");
        assertThat(c.getComissaoPercentual()).isEqualByComparingTo("15");
        assertThat(c.getComissaoValor()).isEqualByComparingTo("15.00");
        assertThat(c.getComissaoNaoRecebida()).isEqualByComparingTo("0");
    }

    @Test
    void semTaxaDeServicoNaoTemComissaoMasMostraOQuantoSeria() {
        Comanda c = comanda("2026-12-20T02:30:00Z");

        c.fechar(false, null, null, pix("100"), null);
        c.registrarComissao(ZONA);

        assertThat(c.getComissaoValor()).isEqualByComparingTo("0");
        assertThat(c.getComissaoNaoRecebida()).isEqualByComparingTo("15.00");
    }

    @Test
    void mudarOCadastroDepoisNaoAlteraAComissaoGravada() {
        Comanda c = comanda("2026-12-20T02:30:00Z");
        c.fechar(true, null, null, pix("110"), null);
        c.registrarComissao(ZONA);

        c.getGarcom().definirDiasEComissoes(Set.of(DiaSemana.SAB), BigDecimal.ONE, null, null);

        assertThat(c.getComissaoPercentual()).isEqualByComparingTo("15");
        assertThat(c.getComissaoValor()).isEqualByComparingTo("15.00");
    }

    @Test
    void reajustarOProdutoNaoAlteraVendaNemComissaoGravadas() {
        Comanda c = comanda("2026-12-20T02:30:00Z");
        Produto p = c.getItens().get(0).getProduto();
        c.fechar(true, null, null, pix("110"), null);
        c.registrarComissao(ZONA);

        p.atualizarDados("SKU-1", "Prato", null, UnidadeMedida.UN, BigDecimal.ONE, new BigDecimal("150"), 0, null, null);

        assertThat(c.getItens().get(0).getTotal()).isEqualByComparingTo("100");
        assertThat(c.getSubtotal()).isEqualByComparingTo("100");
        assertThat(c.getTotal()).isEqualByComparingTo("110");
        assertThat(c.getComissaoValor()).isEqualByComparingTo("15.00");
    }

    @Test
    void semGarcomNaoGravaComissao() {
        Comanda c = comanda("2026-12-20T02:30:00Z");
        ReflectionTestUtils.setField(c, "garcom", null);

        c.fechar(true, null, null, pix("110"), null);
        c.registrarComissao(ZONA);

        assertThat(c.getComissaoValor()).isNull();
        assertThat(c.getComissaoData()).isNull();
    }

    /** Padrão 10%, noite 12%, sexta 8% e sábado 15%. */
    private static Garcom garcom() {
        Garcom g = new Garcom("Ana", Turno.NOITE);
        g.definirDiasEComissoes(Set.of(DiaSemana.SEX, DiaSemana.SAB), null,
                Map.of(Turno.NOITE, new BigDecimal("12")),
                Map.of(DiaSemana.SEX, new BigDecimal("8"), DiaSemana.SAB, new BigDecimal("15")));
        return g;
    }

    /** Um item de R$ 100. */
    private static Comanda comanda(String abertaEm) {
        Comanda c = new Comanda(1, "5", null, null, garcom(), null);
        ReflectionTestUtils.setField(c, "abertaEm", OffsetDateTime.parse(abertaEm));
        Produto p = new Produto("SKU-1", "Prato");
        p.atualizarDados("SKU-1", "Prato", null, UnidadeMedida.UN, BigDecimal.ONE, new BigDecimal("100"), 0, null, null);
        ReflectionTestUtils.setField(p, "id", 1L);
        c.lancarItem(p, 1, null, null);
        return c;
    }

    private static List<Pagamento> pix(String valor) {
        return List.of(new Pagamento(FormaPagamento.PIX, new BigDecimal(valor)));
    }
}

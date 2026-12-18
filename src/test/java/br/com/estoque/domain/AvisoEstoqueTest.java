package br.com.estoque.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AvisoEstoqueTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");

    private static OffsetDateTime em(String dataHora) {
        return OffsetDateTime.parse(dataHora + ":00-03:00");
    }

    private static AvisoEstoque aviso(ModoAviso modo, Integer horas, LocalTime horario, OffsetDateTime agora) {
        AvisoEstoque a = new AvisoEstoque(new Usuario("Ana Souza", "ana@x.com", "h", Perfil.ADMIN));
        a.configurar(true, Set.of(CanalAviso.EMAIL), modo, horas, horario, agora);
        return a;
    }

    @Test
    void intervaloAvisaLogoEDepoisSoACadaNHoras() {
        OffsetDateTime t = em("2026-12-18T10:00");
        AvisoEstoque a = aviso(ModoAviso.INTERVALO, 4, null, t);
        assertThat(a.devido(t, ZONA)).isTrue();

        a.registrarEnvio(Set.of(1L), "tk", t);
        assertThat(a.devido(t.plusHours(3).plusMinutes(59), ZONA)).isFalse();
        assertThat(a.devido(t.plusHours(4), ZONA)).isTrue();
        assertThat(a.proximoEnvio(t.plusHours(1), ZONA)).isEqualTo(t.plusHours(4));
    }

    @Test
    void diarioSoAvisaNoHorario() {
        // Ligou às 15h para avisar às 8h: hoje não avisa mais, só amanhã às 8h
        OffsetDateTime ligou = em("2026-12-18T15:00");
        AvisoEstoque a = aviso(ModoAviso.DIARIO, null, LocalTime.of(8, 0), ligou);
        assertThat(a.devido(ligou, ZONA)).isFalse();
        assertThat(a.devido(em("2026-12-19T07:59"), ZONA)).isFalse();
        assertThat(a.devido(em("2026-12-19T08:00"), ZONA)).isTrue();

        a.registrarEnvio(Set.of(1L), "tk", em("2026-12-19T08:00"));
        assertThat(a.devido(em("2026-12-19T18:00"), ZONA)).isFalse();
        assertThat(a.proximoEnvio(em("2026-12-19T18:00"), ZONA)).isEqualTo(em("2026-12-20T08:00"));
    }

    @Test
    void diarioNaoAvisaForaDoHorarioQuandoOProdutoCaiDuranteODia() {
        AvisoEstoque a = aviso(ModoAviso.DIARIO, null, LocalTime.of(8, 0), em("2026-12-10T09:00"));
        // Último envio há dias; às 14h59 estava tudo certo; às 15h um produto cai
        a.registrarEnvio(Set.of(), null, em("2026-12-15T08:00"));
        a.registrarLivre(em("2026-12-18T14:59"));
        assertThat(a.devido(em("2026-12-18T15:00"), ZONA)).isFalse();
        assertThat(a.devido(em("2026-12-19T08:00"), ZONA)).isTrue();
    }

    @Test
    void diarioAvisaAoReligarDepoisDoHorarioSePerdeuAJanela() {
        // Servidor desligado à noite: às 20h estava tudo certo, religou às 9h com produto pendente
        AvisoEstoque a = aviso(ModoAviso.DIARIO, null, LocalTime.of(8, 0), em("2026-12-10T09:00"));
        a.registrarLivre(em("2026-12-18T20:00"));
        assertThat(a.devido(em("2026-12-19T09:00"), ZONA)).isTrue();
    }

    @Test
    void confirmarInterrompeAteOutroProdutoFicarAbaixo() {
        OffsetDateTime t = em("2026-12-18T10:00");
        AvisoEstoque a = aviso(ModoAviso.INTERVALO, 1, null, t);
        a.registrarEnvio(Set.of(1L, 2L), "tk", t);
        assertThat(a.aguardandoConfirmacao()).isTrue();

        assertThat(a.confirmar(t.plusMinutes(5))).isEqualTo(2);
        assertThat(a.getToken()).isNull();
        assertThat(a.aguardandoConfirmacao()).isFalse();
        assertThat(a.pendentes(Set.of(1L, 2L))).isEmpty();

        // Outro produto caiu: só ele fica pendente
        assertThat(a.pendentes(Set.of(1L, 2L, 3L))).containsExactly(3L);
    }

    @Test
    void produtoRepostoQueCaiDeNovoVoltaAAvisar() {
        OffsetDateTime t = em("2026-12-18T10:00");
        AvisoEstoque a = aviso(ModoAviso.INTERVALO, 1, null, t);
        a.registrarEnvio(Set.of(1L), "tk", t);
        a.confirmar(t);

        a.sincronizar(Set.of());              // produto 1 foi reposto
        assertThat(a.getProdutosConfirmados()).isEmpty();
        assertThat(a.pendentes(Set.of(1L))).containsExactly(1L); // caiu de novo
    }

    @Test
    void mudarAPeriodicidadeReiniciaAContagem() {
        OffsetDateTime t = em("2026-12-18T10:00");
        AvisoEstoque a = aviso(ModoAviso.INTERVALO, 4, null, t);
        a.registrarEnvio(Set.of(1L), "tk", t);
        assertThat(a.devido(t.plusHours(1), ZONA)).isFalse();

        a.configurar(true, Set.of(CanalAviso.EMAIL), ModoAviso.INTERVALO, 1, null, t.plusHours(1));
        assertThat(a.devido(t.plusHours(1), ZONA)).isTrue();
    }

    @Test
    void desligadoNuncaEstaDevido() {
        OffsetDateTime t = em("2026-12-18T10:00");
        AvisoEstoque a = aviso(ModoAviso.INTERVALO, 1, null, t);
        a.configurar(false, Set.of(CanalAviso.EMAIL), ModoAviso.INTERVALO, 1, null, t);
        assertThat(a.devido(t.plusDays(1), ZONA)).isFalse();
        assertThat(a.proximoEnvio(t, ZONA)).isNull();
    }

    @Test
    void conversoresIdaEVolta() {
        ConjuntoIdsConverter ids = new ConjuntoIdsConverter();
        assertThat(ids.convertToDatabaseColumn(Set.of(9L, 1L, 5L))).isEqualTo("1,5,9");
        assertThat(ids.convertToEntityAttribute("1,5,9")).containsExactly(1L, 5L, 9L);
        assertThat(ids.convertToEntityAttribute("")).isEmpty();

        CanaisAvisoConverter canais = new CanaisAvisoConverter();
        assertThat(canais.convertToDatabaseColumn(Set.of(CanalAviso.WHATSAPP, CanalAviso.EMAIL)))
                .isEqualTo("EMAIL,WHATSAPP");
        assertThat(canais.convertToEntityAttribute("EMAIL")).containsExactly(CanalAviso.EMAIL);
    }
}

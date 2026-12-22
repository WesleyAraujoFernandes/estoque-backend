package br.com.estoque.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AlertaTest {

    private static final OffsetDateTime AGORA = OffsetDateTime.parse("2026-12-22T10:00:00-03:00");

    private final Alerta alerta = new Alerta(new Produto("SKU-1", "Suco"), ImportanciaAlerta.MEDIA, AGORA);

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "0,10,ALTA", "5,10,ALTA", "6,10,MEDIA", "10,10,MEDIA", "11,10,BAIXA", "15,10,BAIXA", "16,10,-",
            // Mínimo ímpar e mínimo zero
            "2,5,ALTA", "3,5,MEDIA", "7,5,BAIXA", "8,5,-", "0,0,ALTA", "1,0,-",
            // Sem estourar o int
            "2000000000,2000000000,MEDIA"})
    void importanciaPelaProximidadeDoMinimo(int saldo, int minimo, ImportanciaAlerta esperada) {
        assertThat(ImportanciaAlerta.de(saldo, minimo)).isEqualTo(esperada);
    }

    @Test
    void soReapareceQuandoPiora() {
        assertThat(alerta.atualizar(ImportanciaAlerta.MEDIA, AGORA.plusHours(1))).isFalse();
        assertThat(alerta.atualizar(ImportanciaAlerta.BAIXA, AGORA.plusHours(2))).isFalse();
        assertThat(alerta.atualizar(ImportanciaAlerta.ALTA, AGORA.plusHours(3))).isTrue();
        assertThat(alerta.getImportancia()).isEqualTo(ImportanciaAlerta.ALTA);
        assertThat(alerta.getCriadoEm()).isEqualTo(AGORA);
    }

    @Test
    void reposicaoEncerraENovaQuedaReabreComNovaData() {
        alerta.configurar(true, PeriodicidadeAlerta.SEMANAL);

        assertThat(alerta.atualizar(null, AGORA.plusDays(1))).isFalse();
        assertThat(alerta.isAberto()).isFalse();
        // Continuar reposto não muda a data do encerramento
        alerta.atualizar(null, AGORA.plusDays(2));
        assertThat(alerta.getEncerradoEm()).isEqualTo(AGORA.plusDays(1));

        // Reabre até com importância menor que a anterior
        assertThat(alerta.atualizar(ImportanciaAlerta.BAIXA, AGORA.plusDays(3))).isTrue();
        assertThat(alerta.isAberto()).isTrue();
        assertThat(alerta.getCriadoEm()).isEqualTo(AGORA.plusDays(3));
        assertThat(alerta.getPeriodicidade()).isEqualTo(PeriodicidadeAlerta.SEMANAL);
    }

    @Test
    void periodicidade() {
        LocalDate hoje = LocalDate.of(2026, 12, 22);
        assertThat(PeriodicidadeAlerta.A_CADA_LOGIN.deveExibir(hoje, hoje)).isTrue();
        assertThat(PeriodicidadeAlerta.DIARIA.deveExibir(null, hoje)).isTrue();
        assertThat(PeriodicidadeAlerta.DIARIA.deveExibir(hoje, hoje)).isFalse();
        assertThat(PeriodicidadeAlerta.DIARIA.deveExibir(hoje.minusDays(1), hoje)).isTrue();
        assertThat(PeriodicidadeAlerta.SEMANAL.deveExibir(hoje.minusDays(6), hoje)).isFalse();
        assertThat(PeriodicidadeAlerta.SEMANAL.deveExibir(hoje.minusDays(7), hoje)).isTrue();
    }
}

package br.com.estoque.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * Turno e dia de trabalho de um horário: manhã das 6h às 12h, tarde das 12h às 18h e noite das 18h às 6h.
 * A madrugada pertence ao dia em que o turno começou (sábado à 1h é a noite de sexta).
 */
public record TurnoTrabalho(Turno turno, LocalDate data) {

    public static TurnoTrabalho em(OffsetDateTime momento, ZoneId zona) {
        LocalDateTime local = momento.atZoneSameInstant(zona).toLocalDateTime();
        int hora = local.getHour();
        if (hora < 6) {
            return new TurnoTrabalho(Turno.NOITE, local.toLocalDate().minusDays(1));
        }
        Turno turno = hora < 12 ? Turno.MANHA : hora < 18 ? Turno.TARDE : Turno.NOITE;
        return new TurnoTrabalho(turno, local.toLocalDate());
    }

    public DiaSemana dia() {
        return DiaSemana.values()[data.getDayOfWeek().getValue() - 1];
    }
}

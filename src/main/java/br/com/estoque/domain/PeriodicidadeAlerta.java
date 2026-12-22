package br.com.estoque.domain;

import java.time.LocalDate;

/** De quanto em quanto tempo o alerta não descartado volta a aparecer no login. */
public enum PeriodicidadeAlerta {
    A_CADA_LOGIN(0),
    DIARIA(1),
    SEMANAL(7);

    private final int dias;

    PeriodicidadeAlerta(int dias) {
        this.dias = dias;
    }

    /** @param ultimaExibicao dia em que o usuário viu o alerta pela última vez (null se nunca viu) */
    public boolean deveExibir(LocalDate ultimaExibicao, LocalDate hoje) {
        return ultimaExibicao == null || !ultimaExibicao.plusDays(dias).isAfter(hoje);
    }
}

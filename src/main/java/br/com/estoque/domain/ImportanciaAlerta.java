package br.com.estoque.domain;

/** Importância do alerta, pela proximidade do saldo com o estoque mínimo. Declarada da menor para a maior. */
public enum ImportanciaAlerta {
    /** Acima do mínimo, mas até 50% acima dele. */
    BAIXA(1),
    /** No mínimo ou abaixo. */
    MEDIA(2),
    /** Metade do mínimo ou menos, ou sem estoque. */
    ALTA(3);

    private final int nivel;

    ImportanciaAlerta(int nivel) {
        this.nivel = nivel;
    }

    public int getNivel() {
        return nivel;
    }

    public boolean maiorQue(ImportanciaAlerta outra) {
        return nivel > outra.nivel;
    }

    /** @return null se o saldo está longe do mínimo (sem alerta) */
    public static ImportanciaAlerta de(int saldo, int minimo) {
        if (saldo <= 0 || saldo * 2L <= minimo) {
            return ALTA;
        }
        if (saldo <= minimo) {
            return MEDIA;
        }
        return saldo * 2L <= minimo * 3L ? BAIXA : null;
    }

    static ImportanciaAlerta doNivel(int nivel) {
        for (ImportanciaAlerta i : values()) {
            if (i.nivel == nivel) {
                return i;
            }
        }
        throw new IllegalArgumentException("Importância desconhecida: " + nivel);
    }
}

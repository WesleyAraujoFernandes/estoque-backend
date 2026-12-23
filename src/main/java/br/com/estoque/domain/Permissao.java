package br.com.estoque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Uma ação liberada num módulo. No Spring Security vira a authority "MODULO_ACAO". */
@Embeddable
public record Permissao(
        @Enumerated(EnumType.STRING) @Column(name = "modulo", nullable = false, length = 40) Modulo modulo,
        @Enumerated(EnumType.STRING) @Column(name = "acao", nullable = false, length = 20) Acao acao) {

    /** Todas as que existem. */
    public static final Set<Permissao> TODAS = Arrays.stream(Modulo.values())
            .flatMap(m -> m.getAcoes().stream().map(a -> new Permissao(m, a)))
            .collect(Collectors.collectingAndThen(
                    Collectors.toCollection(LinkedHashSet::new), Collections::unmodifiableSet));

    public String codigo() {
        return modulo.name() + "_" + acao.name();
    }
}

package br.com.estoque.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Conjunto de ids gravado como texto "1,5,9". Devolve sempre um conjunto imutável. */
@Converter
public class ConjuntoIdsConverter implements AttributeConverter<Set<Long>, String> {

    @Override
    public String convertToDatabaseColumn(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "";
        }
        return new TreeSet<>(ids).stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    @Override
    public Set<Long> convertToEntityAttribute(String texto) {
        if (texto == null || texto.isBlank()) {
            return Set.of();
        }
        TreeSet<Long> ids = Arrays.stream(texto.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::valueOf)
                .collect(Collectors.toCollection(TreeSet::new));
        return Collections.unmodifiableSet(ids);
    }
}

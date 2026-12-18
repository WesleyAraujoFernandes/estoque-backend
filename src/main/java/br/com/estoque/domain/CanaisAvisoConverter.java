package br.com.estoque.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Canais gravados como texto "EMAIL,WHATSAPP". Devolve sempre um conjunto imutável. */
@Converter
public class CanaisAvisoConverter implements AttributeConverter<Set<CanalAviso>, String> {

    @Override
    public String convertToDatabaseColumn(Set<CanalAviso> canais) {
        if (canais == null || canais.isEmpty()) {
            return "";
        }
        return EnumSet.copyOf(canais).stream().map(Enum::name).collect(Collectors.joining(","));
    }

    @Override
    public Set<CanalAviso> convertToEntityAttribute(String texto) {
        EnumSet<CanalAviso> canais = EnumSet.noneOf(CanalAviso.class);
        if (texto != null) {
            Arrays.stream(texto.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(s -> canais.add(CanalAviso.valueOf(s)));
        }
        return Collections.unmodifiableSet(canais);
    }
}

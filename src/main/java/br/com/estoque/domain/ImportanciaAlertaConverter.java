package br.com.estoque.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Grava a importância como número, para o banco ordenar da mais baixa para a mais alta. */
@Converter
public class ImportanciaAlertaConverter implements AttributeConverter<ImportanciaAlerta, Short> {

    @Override
    public Short convertToDatabaseColumn(ImportanciaAlerta importancia) {
        return importancia == null ? null : (short) importancia.getNivel();
    }

    @Override
    public ImportanciaAlerta convertToEntityAttribute(Short nivel) {
        return nivel == null ? null : ImportanciaAlerta.doNivel(nivel);
    }
}

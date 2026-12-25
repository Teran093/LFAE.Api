package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Maps ConsentPurpose to the lowercase text the consents table stores. */
@Converter(autoApply = true)
public class ConsentPurposeConverter implements AttributeConverter<ConsentPurpose, String> {
    @Override
    public String convertToDatabaseColumn(ConsentPurpose purpose) {
        if (purpose == null) {
            return null;
        }
        return purpose.dbValue();
    }

    @Override
    public ConsentPurpose convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return ConsentPurpose.fromDbValue(dbData);
    }
}

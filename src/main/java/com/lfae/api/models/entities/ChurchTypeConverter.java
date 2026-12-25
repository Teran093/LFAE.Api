package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Maps ChurchType to the lowercase text the churches table stores. */
@Converter(autoApply = true)
public class ChurchTypeConverter implements AttributeConverter<ChurchType, String> {
    @Override
    public String convertToDatabaseColumn(ChurchType type) {
        if (type == null) {
            return null;
        }
        return type.dbValue();
    }

    @Override
    public ChurchType convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return ChurchType.fromDbValue(dbData);
    }
}

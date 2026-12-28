package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Maps RegistrationStatus to the lowercase text the events table stores. */
@Converter(autoApply = true)
public class RegistrationStatusConverter implements AttributeConverter<RegistrationStatus, String> {
    @Override
    public String convertToDatabaseColumn(RegistrationStatus status) {
        if (status == null) {
            return null;
        }
        return status.dbValue();
    }

    @Override
    public RegistrationStatus convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return RegistrationStatus.fromDbValue(dbData);
    }
}

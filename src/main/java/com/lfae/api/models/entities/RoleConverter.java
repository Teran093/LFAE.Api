package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Maps Role to the lowercase text the user table stores */
@Converter(autoApply = true)
public class RoleConverter implements AttributeConverter<Role, String> {
    @Override
    public String convertToDatabaseColumn(Role role) {
        return role == null ? null : role.dbValue();
    }

    @Override
    public Role convertToEntityAttribute(String dbData) {
        return dbData == null ? null : Role.fromDbValue(dbData);
    }
}

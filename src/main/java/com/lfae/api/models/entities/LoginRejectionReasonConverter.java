package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Maps LoginRejectionReason to the lowercase text the activity_log table stores. */
@Converter(autoApply = true)
public class LoginRejectionReasonConverter implements AttributeConverter<LoginRejectionReason, String> {
    @Override
    public String convertToDatabaseColumn(LoginRejectionReason loginRejectionReason) {
        return loginRejectionReason == null ? null : loginRejectionReason.dbValue();
    }

    @Override
    public LoginRejectionReason convertToEntityAttribute(String dbData) {
        return dbData == null ? null : LoginRejectionReason.fromDbValue(dbData);
    }
}

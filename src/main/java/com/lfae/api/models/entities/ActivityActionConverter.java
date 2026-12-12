package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Maps ActivityAction to the lowercase text the activity_log table stores. */
@Converter(autoApply = true)
public class ActivityActionConverter implements AttributeConverter<ActivityAction, String> {
    @Override
    public String convertToDatabaseColumn(ActivityAction activityAction) {
        return activityAction == null ? null : activityAction.dbValue();
    }

    @Override
    public ActivityAction convertToEntityAttribute(String dbData) {
        return dbData == null ? null : ActivityAction.fromDbValue(dbData);
    }
}

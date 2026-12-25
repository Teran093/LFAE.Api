package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.DayOfWeek;

/**
 * Maps DayOfWeek to the ISO number the tables store (1 = Monday ... 7 = Sunday). Without it,
 * Hibernate would store the enum's position (Monday = 0), which the table's check rejects.
 */
@Converter
public class WeekdayConverter implements AttributeConverter<DayOfWeek, Short> {
    @Override
    public Short convertToDatabaseColumn(DayOfWeek weekday) {
        if (weekday == null) {
            return null;
        }
        return (short) weekday.getValue();
    }

    @Override
    public DayOfWeek convertToEntityAttribute(Short dbData) {
        if (dbData == null) {
            return null;
        }
        return DayOfWeek.of(dbData);
    }
}

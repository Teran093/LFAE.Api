package com.lfae.api.models.entities;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Maps ImageKind to the lowercase text the church_images table stores. */
@Converter(autoApply = true)
public class ImageKindConverter implements AttributeConverter<ImageKind, String> {
    @Override
    public String convertToDatabaseColumn(ImageKind kind) {
        if (kind == null) {
            return null;
        }
        return kind.dbValue();
    }

    @Override
    public ImageKind convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return ImageKind.fromDbValue(dbData);
    }
}

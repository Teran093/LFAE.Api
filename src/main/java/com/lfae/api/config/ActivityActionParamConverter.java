package com.lfae.api.config;

import com.lfae.api.models.entities.ActivityAction;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Reads ?action=role_change, the lowercase value the JSON uses too: without it that's a 400, as
 * Spring's own enum conversion only reads ROLE_CHANGE (which still works). Spring Boot registers
 * Converter beans for request parameters. Unknown values are a 400.
 */
@Component
public class ActivityActionParamConverter implements Converter<String, ActivityAction> {
    @Override
    public ActivityAction convert(String source) {
        return Arrays.stream(ActivityAction.values())
                .filter(action -> action.dbValue().equals(source))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown activity action"));
    }
}

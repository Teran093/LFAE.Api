package com.lfae.api.models.dto;

import com.lfae.api.models.entities.RegistrationStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

/** The dashboard's event form: how its JSON is read and cleaned, and what @Valid refuses. */
@JsonTest
class EventRequestJsonTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final String FORM = """
            {
              "slug": "conference",
              "startDate": "2027-07-09", "endDate": "2027-07-11", "startTime": "20:00", "endTime": "13:00",
              "churchId": null,
              "place": {
                "venue": " Hotel Example ", "address": "", "city": " Madrid ", "countryCode": "es",
                "latitude": 40.416775, "longitude": -3.70379
              },
              "registration": "open", "registrationUrl": " https://example.org/form ",
              "translations": [{"languageCode": "en", "title": " Conference ", "summary": "", "description": null, "city": " "}],
              "version": 1
            }
            """;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void theFormIsReadAndItsTextsCleaned() {
        EventRequest request = jsonMapper.readValue(FORM, EventRequest.class);

        assertThat(VALIDATOR.validate(request)).isEmpty();
        assertThat(request.startDate()).isEqualTo(LocalDate.parse("2027-07-09"));
        assertThat(request.startTime()).isEqualTo(LocalTime.of(20, 0));
        assertThat(request.place().venue()).isEqualTo("Hotel Example");
        assertThat(request.place().address()).isNull();
        assertThat(request.place().city()).isEqualTo("Madrid");
        assertThat(request.place().countryCode()).isEqualTo("ES");
        assertThat(request.registration()).isEqualTo(RegistrationStatus.OPEN);
        assertThat(request.registrationUrl()).isEqualTo("https://example.org/form");
        assertThat(request.translations().getFirst()).isEqualTo(new EventTranslationDto("en", "Conference", null, null, null));
    }

    @Test
    void aOneDayEventHasNoEndDateAndNoFormWhenNoneIsNeeded() {
        EventRequest request = with("""
                {"endDate": "2027-07-09", "endTime": "22:00", "registration": "not_needed"}""");

        assertThat(VALIDATOR.validate(request)).isEmpty();
        assertThat(request.endDate()).isNull();
        assertThat(request.registrationUrl()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '~', textBlock = """
            {"slug": "Not A Slug"}                                      | slug
            {"slug": null}                                              | slug
            {"startDate": null}                                         | startDate
            {"endDate": "2027-07-08"}                                   | inOrder
            {"startTime": null}                                         | inOrder
            {"endDate": null}                                           | inOrder
            {"endDate": "2027-07-09", "endTime": "20:00"}               | inOrder
            {"place": null}                                             | inOnePlace
            {"churchId": "0b0e7a52-6f0c-4a57-9d5b-0a4b7a3f1c11"}        | inOnePlace
            {"place": {"countryCode": "ES"}}                            | place.city
            {"place": {"city": "Madrid"}}                               | place.countryCode
            {"place": {"city": "Madrid", "countryCode": "ES", "latitude": 1}} | place.positionComplete
            {"registration": null}                                      | registration
            {"registrationUrl": null}                                   | registrationComplete
            {"registrationUrl": "http://example.org"}                   | registrationUrl
            {"registrationUrl": "javascript:alert(1)"}                  | registrationUrl
            {"translations": null}                                      | translations
            {"translations": [{"languageCode": "english"}]}             | translations[0].languageCode
            """)
    void validRefuses(String changes, String field) {
        assertThat(VALIDATOR.validate(with(changes)))
                .extracting(ConstraintViolation::getPropertyPath)
                .extracting(Object::toString)
                .containsExactly(field);
    }

    // The checks are for @Valid, not data: the dashboard would send them back
    @Test
    void aPlaceIsWrittenWithoutItsChecks() {
        EventPlaceDto place = jsonMapper.readValue(FORM, EventRequest.class).place();

        assertThat(jsonMapper.writeValueAsString(place)).doesNotContain("positionComplete");
        assertThat(jsonMapper.writeValueAsString(new EventTranslationDto("en", "A", null, null, null)))
                .isEqualTo("{\"languageCode\":\"en\",\"title\":\"A\",\"summary\":null,\"description\":null,\"city\":null}");
    }

    private EventRequest with(String changes) {
        ObjectNode form = (ObjectNode) jsonMapper.readTree(FORM);
        form.setAll((ObjectNode) jsonMapper.readTree(changes));
        return jsonMapper.treeToValue(form, EventRequest.class);
    }
}

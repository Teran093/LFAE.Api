package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The dashboard's church form: how its JSON is read and cleaned, what @Valid refuses, and the answer. */
@JsonTest
class DashboardChurchJsonTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void theFormIsReadAndItsTextsCleaned() {
        String json = """
                {
                  "type": "mission_center",
                  "slug": " torres-vedras ",
                  "countryCode": "pt",
                  "city": " Torres Vedras ",
                  "address": "   ",
                  "latitude": 39.091234,
                  "longitude": -9.258765,
                  "translations": [
                    {"languageCode": "en", "name": " CODE ", "city": "", "description": null},
                    {"languageCode": "es", "name": "", "city": " ", "description": ""}
                  ],
                  "meetings": []
                }
                """;

        ChurchRequest request = jsonMapper.readValue(json, ChurchRequest.class);

        assertThat(request.type()).isEqualTo(ChurchType.MISSION_CENTER);
        assertThat(request.slug()).isEqualTo("torres-vedras");
        assertThat(request.countryCode()).isEqualTo("PT");
        assertThat(request.city()).isEqualTo("Torres Vedras");
        // An empty field in the form is null, never ""
        assertThat(request.address()).isNull();
        // Exact decimals, as typed
        assertThat(request.latitude()).isEqualByComparingTo("39.091234");
        assertThat(request.translations().get(0).name()).isEqualTo("CODE");
        assertThat(request.translations().get(0).city()).isNull();
        assertThat(request.translations().get(0).isEmpty()).isFalse();
        // Spanish was left empty: the service skips it
        assertThat(request.translations().get(1).isEmpty()).isTrue();
        assertThat(violations(request)).isEmpty();
    }

    @Test
    void theTypeIsOnlyAcceptedInLowercase() {
        String json = """
                {"type": "CHURCH"}
                """;

        assertThatThrownBy(() -> jsonMapper.readValue(json, ChurchRequest.class))
                .isInstanceOf(JacksonException.class);
    }

    @Test
    void validRefusesWhatTheDatabaseWouldRefuse() {
        ChurchRequest wrong = new ChurchRequest(
                null,
                "Torres_Vedras",
                "Portugal",
                "",
                null,
                new BigDecimal("39.091234"),
                null,
                List.of(new ChurchTranslationRequest("english", "CODE", null, null)),
                new ChurchContactRequest("Ana", null, null, null),
                null,
                null);

        assertThat(violations(wrong)).containsExactlyInAnyOrder(
                "type",
                "slug",
                "countryCode",
                "city",
                // Only one coordinate
                "positionComplete",
                "translations[0].languageCode",
                // A name with no email or phone
                "contact.reachable",
                // The list is required: an empty one means no meetings
                "meetings");
    }

    @Test
    void coordinatesOutOfRangeOrTooPreciseAreRefused() {
        ChurchRequest wrong = new ChurchRequest(
                ChurchType.CHURCH,
                "lisboa",
                "PT",
                "Lisboa",
                null,
                new BigDecimal("91"),
                new BigDecimal("-9.1393371"),
                List.of(),
                null,
                List.of(),
                null);

        // 91 is past the pole; 7 decimals don't fit the column (6)
        assertThat(violations(wrong)).containsExactlyInAnyOrder("latitude", "longitude");
    }

    @Test
    void theAnswerHasEveryFieldTheFormNeeds() {
        DashboardChurchResponse church = new DashboardChurchResponse(
                UUID.fromString("3f2a9c1e-5b7d-4e8a-9c21-7d4e5f6a8b90"),
                ChurchType.CHURCH,
                "lisboa",
                "PT",
                "Lisboa",
                null,
                null,
                null,
                List.of(new ChurchTranslationResponse("en", "Church in Lisbon", "Lisbon",
                        "First paragraph.\n\nSecond paragraph.")),
                null,
                List.of(),
                null,
                List.of(),
                Instant.parse("2026-12-16T10:00:00Z"),
                Instant.parse("2026-12-16T11:00:00Z"),
                4);

        String json = jsonMapper.writeValueAsString(church);

        assertThat(json).contains("\"id\":\"3f2a9c1e-5b7d-4e8a-9c21-7d4e5f6a8b90\"");
        assertThat(json).contains("\"type\":\"church\"");
        // The description as one text for the form's textarea, not a list of paragraphs
        assertThat(json).contains("\"description\":\"First paragraph.\\n\\nSecond paragraph.\"");
        assertThat(json).contains("\"updatedAt\":\"2026-12-16T11:00:00Z\"");
        assertThat(json).contains("\"version\":4");
        // Missing values are sent as null, so the form always sees every field
        assertThat(json).contains("\"address\":null");
        assertThat(json).contains("\"latitude\":null");
        assertThat(json).contains("\"contact\":null");
        assertThat(json).contains("\"cover\":null");
        assertThat(json).contains("\"gallery\":[]");
    }

    // The names of the fields @Valid would refuse
    private static List<String> violations(ChurchRequest request) {
        Set<ConstraintViolation<ChurchRequest>> found = VALIDATOR.validate(request);
        return found.stream()
                .map(violation -> violation.getPropertyPath().toString())
                .toList();
    }
}

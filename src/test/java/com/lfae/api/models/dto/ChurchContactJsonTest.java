package com.lfae.api.models.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A church's contact and its consent: how the form's JSON is read, what @Valid refuses, and the answer. */
@JsonTest
class ChurchContactJsonTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void theContactIsReadAndItsTextsCleaned() {
        String json = """
                {
                  "name": " Ana ", "email": " Ana@Example.com ", "phone": "  ",
                  "newConsent": {"givenAt": "2026-12-01", "note": " Signed form, office folder "}
                }
                """;

        ChurchContactRequest contact = jsonMapper.readValue(json, ChurchContactRequest.class);

        assertThat(contact.name()).isEqualTo("Ana");
        assertThat(contact.email()).isEqualTo("ana@example.com");
        assertThat(contact.phone()).isNull();
        assertThat(contact.newConsent().givenAt()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(contact.newConsent().note()).isEqualTo("Signed form, office folder");
        assertThat(violations(contact)).isEmpty();
    }

    @Test
    void aContactNeedsANameAndAWayToReachIt() {
        assertThat(violations(new ChurchContactRequest("Ana", "ana@example.com", null, null))).isEmpty();
        assertThat(violations(new ChurchContactRequest("Ana", null, "+351 912 345 678", null))).isEmpty();

        assertThat(violations(new ChurchContactRequest(" ", "ana@example.com", null, null))).containsExactly("name");
        assertThat(violations(new ChurchContactRequest("Ana", "", " ", null))).containsExactly("reachable");
    }

    @Test
    void aWrongEmailOrPhoneIsRefused() {
        ChurchContactRequest wrong = new ChurchContactRequest("Ana", "ana at example", "ask at the door", null);

        assertThat(violations(wrong)).containsExactlyInAnyOrder("email", "phone");
    }

    @Test
    void aConsentNeedsItsDateAndItsNote() {
        ChurchContactRequest contact = new ChurchContactRequest("Ana", "ana@example.com", null,
                new NewConsentRequest(null, "  "));

        assertThat(violations(contact)).containsExactlyInAnyOrder("newConsent.givenAt", "newConsent.note");
    }

    @Test
    void sendingBackTheAnswerRecordsNoNewConsent() {
        DashboardChurchContactResponse answer = new DashboardChurchContactResponse("Ana", "ana@example.com", null,
                new ConsentResponse(LocalDate.of(2026, 12, 1), "Signed form", Instant.parse("2026-12-02T10:00:00Z")));

        String json = jsonMapper.writeValueAsString(answer);
        assertThat(json).contains("\"givenAt\":\"2026-12-01\"");
        assertThat(json).contains("\"phone\":null");

        ChurchContactRequest sentBack = jsonMapper.readValue(json, ChurchContactRequest.class);
        assertThat(sentBack.name()).isEqualTo("Ana");
        assertThat(sentBack.newConsent()).isNull();
    }

    // The names of the fields @Valid would refuse
    private static List<String> violations(ChurchContactRequest contact) {
        return VALIDATOR.validate(contact).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .toList();
    }
}

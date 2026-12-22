package com.lfae.api.models.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Meeting types and a church's meetings: how their JSON is read and written, and what @Valid refuses. */
@JsonTest
class MeetingJsonTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final UUID TYPE_ID = UUID.fromString("3f2a9c1e-5b7d-4e8a-9c21-7d4e5f6a8b90");

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void aMeetingIsReadAsTheWebsiteWritesIt() {
        String json = """
                {"meetingTypeId": "3f2a9c1e-5b7d-4e8a-9c21-7d4e5f6a8b90", "weekday": "sunday", "startTime": "10:30"}
                """;

        ChurchMeetingRequest meeting = jsonMapper.readValue(json, ChurchMeetingRequest.class);

        assertThat(meeting.meetingTypeId()).isEqualTo(TYPE_ID);
        assertThat(meeting.toDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
        assertThat(meeting.startTime()).isEqualTo(LocalTime.of(10, 30));
        assertThat(violations(meeting)).isEmpty();
    }

    @Test
    void aTimeWithSecondsIsRefused() {
        String json = """
                {"meetingTypeId": "3f2a9c1e-5b7d-4e8a-9c21-7d4e5f6a8b90", "weekday": "sunday", "startTime": "10:30:00"}
                """;

        assertThatThrownBy(() -> jsonMapper.readValue(json, ChurchMeetingRequest.class))
                .isInstanceOf(JacksonException.class);
    }

    @Test
    void aMeetingNeedsItsTypeAKnownDayAndATime() {
        ChurchMeetingRequest wrong = new ChurchMeetingRequest(null, "Sunday", null);

        assertThat(violations(wrong)).containsExactlyInAnyOrder("meetingTypeId", "weekday", "startTime");
    }

    @Test
    void theFormSendsBackTheMeetingItReceived() {
        ChurchMeetingResponse received = new ChurchMeetingResponse(TYPE_ID, "sunday", LocalTime.of(10, 30));

        String json = jsonMapper.writeValueAsString(received);
        assertThat(json).contains("\"startTime\":\"10:30\"");

        ChurchMeetingRequest sentBack = jsonMapper.readValue(json, ChurchMeetingRequest.class);
        assertThat(sentBack.toDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
        assertThat(sentBack.startTime()).isEqualTo(LocalTime.of(10, 30));
    }

    @Test
    void aTypesNamesAreTrimmedAndAnEmptyOneIsNull() {
        String json = """
                {"translations": [{"languageCode": "en", "name": " Youth meeting "}, {"languageCode": "es", "name": " "}]}
                """;

        MeetingTypeRequest type = jsonMapper.readValue(json, MeetingTypeRequest.class);

        assertThat(type.translations().get(0).name()).isEqualTo("Youth meeting");
        assertThat(type.translations().get(1).name()).isNull();
        assertThat(VALIDATOR.validate(type)).isEmpty();
    }

    @Test
    void aWrongLanguageOrALongNameIsRefused() {
        MeetingTypeRequest wrong = new MeetingTypeRequest(List.of(
                new MeetingTypeTranslationRequest("english", "Youth meeting"),
                new MeetingTypeTranslationRequest("es", "x".repeat(101))));

        List<String> fields = VALIDATOR.validate(wrong).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .toList();
        assertThat(fields).containsExactlyInAnyOrder("translations[0].languageCode", "translations[1].name");
    }

    // The names of the fields @Valid would refuse
    private static List<String> violations(ChurchMeetingRequest meeting) {
        return VALIDATOR.validate(meeting).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .toList();
    }
}

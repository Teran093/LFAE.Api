package com.lfae.api.models.dto;

import com.lfae.api.models.entities.ChurchType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The JSON the website receives for a church, written by the app's own JSON settings. */
@JsonTest
class ChurchResponseJsonTest {

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void aChurchIsWrittenInTheShapeTheWebsiteExpects() {
        ChurchSummaryResponse church = new ChurchSummaryResponse(
                "lisboa",
                ChurchType.MISSION_CENTER,
                "Church in Lisbon",
                "Lisbon",
                new CountryResponse("PT", "Portugal"),
                null,
                new BigDecimal("38.722252"),
                new BigDecimal("-9.139337"),
                List.of(new MeetingResponse("Sunday service", "sunday", LocalTime.of(10, 30))),
                null);

        String json = jsonMapper.writeValueAsString(church);

        assertThat(json).contains("\"type\":\"mission_center\"");
        assertThat(json).contains("\"latitude\":38.722252");
        assertThat(json).contains("\"longitude\":-9.139337");
        assertThat(json).contains("\"weekday\":\"sunday\"");
        assertThat(json).contains("\"startTime\":\"10:30\"");
        assertThat(json).contains("\"country\":{\"code\":\"PT\",\"name\":\"Portugal\"}");
        // Missing values are sent as null, not left out, so the client always sees every field
        assertThat(json).contains("\"address\":null");
        assertThat(json).contains("\"cover\":null");
    }
}

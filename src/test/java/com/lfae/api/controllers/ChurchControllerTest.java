package com.lfae.api.controllers;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchImage;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.ChurchTranslation;
import com.lfae.api.models.entities.ChurchType;
import com.lfae.api.models.entities.Country;
import com.lfae.api.models.entities.Image;
import com.lfae.api.models.entities.ImageTranslation;
import com.lfae.api.models.entities.Language;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.models.entities.MeetingTypeTranslation;
import com.lfae.api.repositories.ChurchImageRepository;
import com.lfae.api.repositories.ChurchRepository;
import com.lfae.api.repositories.ImageRepository;
import com.lfae.api.repositories.MeetingTypeRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The churches' JSON as the website receives it, through HTTP. The service test covers the
 * fallbacks and the order; this one checks the field names, the formats and the status codes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChurchControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ChurchRepository churchRepository;

    @Autowired
    private MeetingTypeRepository meetingTypeRepository;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private ChurchImageRepository churchImageRepository;

    @Autowired
    private EntityManager entityManager;

    // One church with every field filled in, so each one shows up in the JSON
    @BeforeEach
    void createLisbon() {
        Church lisboa = new Church(ChurchType.CHURCH, "lisboa", entityManager.getReference(Country.class, "PT"),
                "Lisboa", null, NOW);
        lisboa.setAddress("Rua Example 1");
        lisboa.setPosition(new BigDecimal("38.722252"), new BigDecimal("-9.139337"));
        lisboa.setContact("Ana", "ana@example.org", null);
        lisboa.getTranslations().add(new ChurchTranslation(lisboa, language("en"), "Church in Lisbon", "Lisbon",
                "First paragraph.\n\nSecond paragraph."));

        MeetingType sundayService = new MeetingType();
        sundayService.getTranslations().add(new MeetingTypeTranslation(sundayService, language("en"), "Sunday service"));
        meetingTypeRepository.save(sundayService);
        lisboa.getMeetings().add(new ChurchMeeting(lisboa, sundayService, DayOfWeek.SUNDAY, LocalTime.of(10, 30)));
        churchRepository.save(lisboa);

        Image cover = new Image("churches/lisboa.webp", Image.WEBP, 1200, 800, 300_000, null, NOW);
        cover.getTranslations().add(new ImageTranslation(cover, language("en"), "A church hall", null));
        churchImageRepository.save(ChurchImage.cover(lisboa, imageRepository.save(cover)));

        // Writes everything and empties Hibernate's cache, so the request reads from the tables
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void theListSendsTheFieldsTheWebsiteReads() throws Exception {
        mockMvc.perform(get("/api/churches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].slug").value("lisboa"))
                // Lowercase, as the client's ChurchType
                .andExpect(jsonPath("$[0].type").value("church"))
                .andExpect(jsonPath("$[0].name").value("Church in Lisbon"))
                .andExpect(jsonPath("$[0].city").value("Lisbon"))
                .andExpect(jsonPath("$[0].country.code").value("PT"))
                .andExpect(jsonPath("$[0].country.name").value("Portugal"))
                .andExpect(jsonPath("$[0].address").value("Rua Example 1"))
                // Numbers, not strings, with every decimal kept
                .andExpect(jsonPath("$[0].latitude").value(38.722252))
                .andExpect(jsonPath("$[0].longitude").value(-9.139337))
                .andExpect(jsonPath("$[0].meetings[0].type").value("Sunday service"))
                .andExpect(jsonPath("$[0].meetings[0].weekday").value("sunday"))
                // "10:30", not Jackson's default "10:30:00"
                .andExpect(jsonPath("$[0].meetings[0].startTime").value("10:30"))
                // The start of the URL depends on the environment (lfae.images.base-url)
                .andExpect(jsonPath("$[0].cover.url").value(endsWith("/churches/lisboa.webp")))
                .andExpect(jsonPath("$[0].cover.alt").value("A church hall"))
                // The list never carries the page's fields
                .andExpect(jsonPath("$[0].description").doesNotExist())
                .andExpect(jsonPath("$[0].contact").doesNotExist())
                // No internal id or dates on the public site
                .andExpect(jsonPath("$[0].id").doesNotExist())
                .andExpect(jsonPath("$[0].createdAt").doesNotExist());
    }

    @Test
    void aChurchPageAddsItsDescriptionContactAndGallery() throws Exception {
        mockMvc.perform(get("/api/churches/lisboa"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("lisboa"))
                .andExpect(jsonPath("$.name").value("Church in Lisbon"))
                // The same fields as the list, flat: not nested inside a "summary"
                .andExpect(jsonPath("$.country.code").value("PT"))
                .andExpect(jsonPath("$.meetings[0].startTime").value("10:30"))
                // One entry per paragraph, ready for a @for in the template
                .andExpect(jsonPath("$.description.length()").value(2))
                .andExpect(jsonPath("$.description[0]").value("First paragraph."))
                .andExpect(jsonPath("$.description[1]").value("Second paragraph."))
                .andExpect(jsonPath("$.contact.name").value("Ana"))
                .andExpect(jsonPath("$.contact.email").value("ana@example.org"))
                // A missing value is sent as null, never left out
                .andExpect(jsonPath("$.contact.phone").value(nullValue()))
                .andExpect(jsonPath("$.cover.caption").value(nullValue()))
                // No gallery photos: an empty list, not null
                .andExpect(jsonPath("$.gallery").isArray())
                .andExpect(jsonPath("$.gallery.length()").value(0));
    }

    @Test
    void anUnknownChurchIsA404WithItsCode() throws Exception {
        mockMvc.perform(get("/api/churches/nowhere"))
                .andExpect(status().isNotFound())
                // The code the website's errorInterceptor reads
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void theCountryFilterIgnoresCaseAndAnUnknownCountryIsAnEmptyList() throws Exception {
        mockMvc.perform(get("/api/churches").param("country", "pt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].slug").value("lisboa"));
        mockMvc.perform(get("/api/churches").param("country", "ES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        // Not an error: the website just shows "no churches here"
        mockMvc.perform(get("/api/churches").param("country", "XX"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private Language language(String code) {
        return entityManager.getReference(Language.class, code);
    }
}

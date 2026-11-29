package com.lfae.api.services;

import com.lfae.api.exceptions.ResourceNotFoundException;
import com.lfae.api.models.dto.EventDto;
import com.lfae.api.models.dto.TranslatedEventRow;
import com.lfae.api.repositories.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private DisplayLanguageResolver displayLanguageResolver;

    @InjectMocks
    private EventService service;

    @BeforeEach
    void setUp() {
        when(displayLanguageResolver.resolve("pt-PT")).thenReturn("pt");
        when(displayLanguageResolver.defaultCode()).thenReturn("en");
    }

    @Test
    void returnsDatesInTheEventTimeZone() {
        // 18:00 UTC in July is 20:00 in Madrid (CEST, +02:00)
        when(eventRepository.findUpcomingTranslated(eq("pt"), eq("en"), any(Instant.class)))
                .thenReturn(List.of(row(Instant.parse("2027-07-10T18:00:00Z"), null, "Europe/Madrid")));

        EventDto event = service.findUpcoming("pt-PT").getFirst();

        assertThat(event.startDate()).isEqualTo(OffsetDateTime.parse("2027-07-10T20:00:00+02:00"));
        assertThat(event.endDate()).isNull();
    }

    @Test
    void throwsNotFoundForAnUnknownEvent() {
        UUID id = UUID.randomUUID();
        when(eventRepository.findTranslatedById(id, "pt", "en")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(id, "pt-PT"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private static TranslatedEventRow row(Instant start, Instant end, String timeZone) {
        return new TranslatedEventRow(UUID.randomUUID(), "pt", "Conferência", null,
                "PT", "Portugal", "Lisboa", null, start, end, timeZone);
    }
}

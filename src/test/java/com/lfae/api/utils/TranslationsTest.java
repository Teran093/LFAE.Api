package com.lfae.api.utils;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.dto.MeetingTypeTranslationRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Reading the texts a form sends; picking stored texts is covered by the services' tests. */
class TranslationsTest {

    @Test
    void mapsTheSentTextsByLanguageWithoutTheEmptyOnes() {
        List<MeetingTypeTranslationRequest> sent = List.of(
                new MeetingTypeTranslationRequest("en", "Sunday service"),
                new MeetingTypeTranslationRequest("pt", "  "),
                new MeetingTypeTranslationRequest("es", "Culto"));

        Map<String, MeetingTypeTranslationRequest> texts = Translations.sentByLanguage(
                sent, MeetingTypeTranslationRequest::languageCode, translation -> translation.name() == null);

        assertThat(texts).containsOnlyKeys("en", "es");
        assertThat(texts.keySet()).containsExactly("en", "es");
    }

    @Test
    void refusesALanguageSentTwice() {
        List<MeetingTypeTranslationRequest> sent = List.of(
                new MeetingTypeTranslationRequest("en", "Sunday service"),
                new MeetingTypeTranslationRequest("en", "Prayer"));

        assertThatThrownBy(() -> Translations.sentByLanguage(
                sent, MeetingTypeTranslationRequest::languageCode, translation -> translation.name() == null))
                .isInstanceOf(BusinessValidationException.class)
                .extracting("errorCode").isEqualTo("DUPLICATE_LANGUAGE");
    }
}

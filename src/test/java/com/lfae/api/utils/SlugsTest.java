package com.lfae.api.utils;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Slugs from the names and cities the ministry writes, and the suggestion when one is taken. */
class SlugsTest {

    // The database's check on churches.slug
    private static final String SLUG_FORMAT = "^[a-z0-9]+(-[a-z0-9]+)*$";

    @Test
    void accentsAndSymbolsAreRemoved() {
        assertThat(Slugs.fromText("Gijón")).isEqualTo("gijon");
        assertThat(Slugs.fromText("CODE – Torres Vedras")).isEqualTo("code-torres-vedras");
        assertThat(Slugs.fromText("São João d'Arcos")).isEqualTo("sao-joao-d-arcos");
        assertThat(Slugs.fromText("Düsseldorf")).isEqualTo("dusseldorf");
        assertThat(Slugs.fromText("  Church in A Coruña!  ")).isEqualTo("church-in-a-coruna");
    }

    @Test
    void lettersWithoutAnAccentMarkAreSpelledOut() {
        assertThat(Slugs.fromText("Straße")).isEqualTo("strasse");
        assertThat(Slugs.fromText("Łódź")).isEqualTo("lodz");
        assertThat(Slugs.fromText("Tromsø")).isEqualTo("tromso");
    }

    @Test
    void nothingUsableGivesNull() {
        assertThat(Slugs.fromText(null)).isNull();
        assertThat(Slugs.fromText("   ")).isNull();
        assertThat(Slugs.fromText("– · –")).isNull();
    }

    @Test
    void aLongTextIsCutWithoutAHyphenAtTheEnd() {
        // 99 letters, then a space: the cut at 100 would end in a hyphen
        String text = "a".repeat(99) + " church";

        String slug = Slugs.fromText(text);

        assertThat(slug).hasSize(99).matches(SLUG_FORMAT);
    }

    @Test
    void theCityComesFirst() {
        assertThat(Slugs.suggest("Gijón", "Church in Gijón", Set.of()::contains)).isEqualTo("gijon");
    }

    @Test
    void aTakenCityGivesTheName() {
        Set<String> taken = Set.of("madrid");

        assertThat(Slugs.suggest("Madrid", "Madrid Centro", taken::contains)).isEqualTo("madrid-centro");
    }

    @Test
    void bothTakenGiveTheNameWithTheFirstFreeNumber() {
        Set<String> taken = Set.of("madrid", "madrid-centro", "madrid-centro-2");

        assertThat(Slugs.suggest("Madrid", "Madrid Centro", taken::contains)).isEqualTo("madrid-centro-3");
    }

    @Test
    void withoutANameTheCityGetsTheNumber() {
        Set<String> taken = Set.of("madrid");

        assertThat(Slugs.suggest("Madrid", null, taken::contains)).isEqualTo("madrid-2");
        assertThat(Slugs.suggest(null, null, taken::contains)).isNull();
    }

    @Test
    void aNumberedSlugStillFitsTheColumn() {
        String longName = "b".repeat(Slugs.MAX_LENGTH);
        Set<String> taken = Set.of("madrid", longName);

        String slug = Slugs.suggest("Madrid", longName, taken::contains);

        assertThat(slug).hasSize(Slugs.MAX_LENGTH).endsWith("-2").matches(SLUG_FORMAT);
    }
}

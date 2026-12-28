package com.lfae.api.utils;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextsTest {

    @Test
    void paragraphsAreSplitAtBlankLinesOnly() {
        assertThat(Texts.paragraphs("One,\nstill one.\r\n  \r\nTwo.\n\n\n\n Three. \n\n"))
                .containsExactly("One,\nstill one.", "Two.", "Three.");
    }

    @Test
    void noTextHasNoParagraphs() {
        assertThat(Texts.paragraphs(null)).isEmpty();
    }
}

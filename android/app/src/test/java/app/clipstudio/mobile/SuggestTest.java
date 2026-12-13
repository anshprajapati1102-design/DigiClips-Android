package app.clipstudio.mobile;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

public class SuggestTest {
    private static Highlight.Word word(String text) {
        return new Highlight.Word(text, 0, 500);
    }

    @Test public void picksTheMostRepeatedTopicFirst() {
        var suggestion = Suggest.of(List.of(word("refund"), word("the"), word("prices"), word("refund"), word("refund")));
        assertEquals("Refund and Prices", suggestion.title());
    }

    @Test public void twoTopicsMakeOneTitle() {
        var suggestion = Suggest.of(List.of(word("refund"), word("prices"), word("refund"), word("prices")));
        assertTrue(suggestion.title().contains(" and ") || suggestion.title().contains("moment"));
    }

    @Test public void emptyTranscriptFallsBackToAPlainTitle() {
        var suggestion = Suggest.of(List.of());
        assertEquals("My clip", suggestion.title());
        assertTrue(suggestion.tags().contains("#shorts"));
    }

    @Test public void tagsAreLowercaseAndStartWithAHash() {
        var suggestion = Suggest.of(List.of(word("Refund"), word("Prices")));
        for (String tag : suggestion.tags()) {
            assertTrue(tag, tag.startsWith("#"));
            assertEquals(tag, tag.toLowerCase(java.util.Locale.ROOT));
            assertFalse(tag, tag.contains(" "));
        }
        assertTrue(suggestion.tags().contains("#refund"));
    }

    @Test public void fillerAndNumbersAreIgnored() {
        var suggestion = Suggest.of(List.of(word("um"), word("12345"), word("a"), word("the")));
        assertEquals("My clip", suggestion.title());
    }

    @Test public void titleStaysShortEnoughForAHookHeader() {
        var suggestion = Suggest.of(List.of(word("extraordinarily"), word("unbelievable")));
        assertTrue(suggestion.title().length() <= 45);
    }
}

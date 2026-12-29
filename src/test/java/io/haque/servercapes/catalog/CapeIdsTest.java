package io.haque.servercapes.catalog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CapeIdsTest {
    @ParameterizedTest
    @ValueSource(strings = {"wizard", "bingo_2027", "faction-red", "7"})
    void acceptsLowercaseLettersDigitsUnderscoreAndHyphen(String id) {
        assertTrue(CapeIds.isValid(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Wizard", "two words", "../players", "a/b", "a\\b", "a.b", "wizard\n"})
    void rejectsEverythingElse(String id) {
        assertFalse(CapeIds.isValid(id));
    }
}

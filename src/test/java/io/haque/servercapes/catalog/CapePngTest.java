package io.haque.servercapes.catalog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.IntBinaryOperator;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CapePngTest {
    /** Alpha of an image that is empty except for one pixel. */
    private static IntBinaryOperator onlyPixel(int x, int y) {
        return (px, py) -> px == x && py == y ? 1 : 0;
    }

    @ParameterizedTest
    @CsvSource({"22,0", "45,0", "22,21", "45,21"})
    void aVisiblePixelInTheWingAreaIsAWingDesign(int x, int y) {
        assertTrue(CapePng.hasWings(onlyPixel(x, y)));
    }

    @ParameterizedTest
    @CsvSource({"21,0", "46,0", "22,22", "0,0"})
    void pixelsOutsideTheWingAreaDoNotCount(int x, int y) {
        assertFalse(CapePng.hasWings(onlyPixel(x, y)));
    }
}

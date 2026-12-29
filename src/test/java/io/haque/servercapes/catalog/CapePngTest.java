package io.haque.servercapes.catalog;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.IntBinaryOperator;

import io.haque.servercapes.TestPngs;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CapePngTest {
    private static final byte[] VALID = TestPngs.solid(64, 32, 0xFFCC2222);

    @Test
    void acceptsAValidFileAndOneThatIsFullyTransparent() {
        assertNull(CapePng.problem(VALID));
        assertNull(CapePng.problem(TestPngs.solid(64, 32, 0)));
    }

    @Test
    void namesWhatIsWrong() {
        assertEquals("not a PNG file", CapePng.problem("hello, this is text".getBytes(UTF_8)));
        assertEquals("not a PNG file", CapePng.problem(new byte[0]));
        assertEquals("must be 64x32 pixels, but is 64x64", CapePng.problem(TestPngs.solid(64, 64, -1)));
    }

    @Test
    void aFileCutAtAnyByteIsRefused() {
        for (int length = 0; length < VALID.length; length++) {
            assertNotNull(CapePng.problem(Arrays.copyOf(VALID, length)), "cut at " + length);
        }
    }

    @Test
    void aHugeImageIsRefusedByItsHeaderAlone() {
        byte[] png = VALID.clone();
        ByteBuffer.wrap(png).putInt(16, 50_000).putInt(20, 50_000);
        assertEquals("must be 64x32 pixels, but is 50000x50000", CapePng.headerProblem(png));
    }

    @Test
    void damagedImageDataIsRefused() {
        byte[] png = VALID.clone();
        Arrays.fill(png, 41, 50, (byte) 0xFF);
        assertEquals("the file is damaged or cannot be read", CapePng.problem(png));
    }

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

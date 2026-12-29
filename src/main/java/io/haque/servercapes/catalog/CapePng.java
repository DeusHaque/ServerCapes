package io.haque.servercapes.catalog;

import java.util.function.IntBinaryOperator;

/** What a valid cape image is. */
public final class CapePng {
    public static final int WIDTH = 64;
    public static final int HEIGHT = 32;

    // The elytra's part of the texture, inclusive
    private static final int WINGS_MIN_X = 22;
    private static final int WINGS_MAX_X = 45;
    private static final int WINGS_MIN_Y = 0;
    private static final int WINGS_MAX_Y = 21;

    private CapePng() {
    }

    /** Whether any pixel in the elytra's part of the image is visible. */
    public static boolean hasWings(IntBinaryOperator alphaAt) {
        for (int x = WINGS_MIN_X; x <= WINGS_MAX_X; x++) {
            for (int y = WINGS_MIN_Y; y <= WINGS_MAX_Y; y++) {
                if (alphaAt.applyAsInt(x, y) != 0) {
                    return true;
                }
            }
        }
        return false;
    }
}

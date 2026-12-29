package io.haque.servercapes.catalog;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.function.IntBinaryOperator;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** What a valid cape image is. */
public final class CapePng {
    public static final int WIDTH = 64;
    public static final int HEIGHT = 32;
    public static final int MAX_BYTES = 65_536;

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final int IHDR = 0x49484452;
    private static final int IEND = 0x49454E44;
    private static final String DAMAGED = "the file is damaged or cannot be read";

    // The elytra's part of the texture, inclusive
    private static final int WINGS_MIN_X = 22;
    private static final int WINGS_MAX_X = 45;
    private static final int WINGS_MIN_Y = 0;
    private static final int WINGS_MAX_Y = 21;

    private CapePng() {
    }

    /** What is wrong with the signature or the dimensions, without unpacking the image. */
    @Nullable
    public static String headerProblem(byte[] png) {
        if (png.length < SIGNATURE.length
                || !Arrays.equals(png, 0, SIGNATURE.length, SIGNATURE, 0, SIGNATURE.length)) {
            return "not a PNG file";
        }
        ByteBuffer data = ByteBuffer.wrap(png);
        if (png.length < 24 || data.getInt(12) != IHDR) {
            return DAMAGED;
        }
        int width = data.getInt(16);
        int height = data.getInt(20);
        if (width != WIDTH || height != HEIGHT) {
            return "must be " + WIDTH + "x" + HEIGHT + " pixels, but is " + width + "x" + height;
        }
        return null;
    }

    /** What makes the file unusable as a cape, apart from its size. */
    @Nullable
    public static String problem(byte[] png) {
        String header = headerProblem(png);
        if (header != null) {
            return header;
        }
        if (!isComplete(png)) {
            return DAMAGED;
        }
        try {
            // Not closed here: read closes it, a second close throws, and it holds memory only
            return ImageIO.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) == null
                    ? DAMAGED : null;
        } catch (IOException | RuntimeException e) {
            return DAMAGED;
        }
    }

    /** False if the file stops before its IEND chunk, as a half-uploaded one does. */
    private static boolean isComplete(byte[] png) {
        ByteBuffer data = ByteBuffer.wrap(png);
        long chunk = 8;
        while (chunk + 12 <= png.length) {
            long end = chunk + 12 + Integer.toUnsignedLong(data.getInt((int) chunk));
            if (data.getInt((int) chunk + 4) == IEND) {
                return end <= png.length;
            }
            chunk = end;
        }
        return false;
    }

    /** Lowercase hex. */
    public static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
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

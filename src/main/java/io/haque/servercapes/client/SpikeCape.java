package io.haque.servercapes.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import io.haque.servercapes.catalog.CapePng;

/** The rendering spike's hardcoded cape. Deleted when the server sends capes. */
final class SpikeCape {
    private SpikeCape() {
    }

    static void wear(UUID player) {
        BufferedImage image = new BufferedImage(CapePng.WIDTH, CapePng.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        fill(image, 0, 21, 0, 16, 0xFFCC2222);
        // Holes
        fill(image, 4, 7, 6, 9, 0);
        fill(image, 15, 18, 6, 9, 0);
        // Wings
        fill(image, 22, 45, 0, 21, 0xFF22CC44);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ClientCapes.addTexture("spike", bytes.toByteArray());
        ClientCapes.updateEquipped(Map.of(player, "spike"));
    }

    /** Bounds are inclusive. */
    private static void fill(BufferedImage image, int minX, int maxX, int minY, int maxY, int argb) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                image.setRGB(x, y, argb);
            }
        }
    }
}

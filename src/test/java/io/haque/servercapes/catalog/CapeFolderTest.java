package io.haque.servercapes.catalog;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import io.haque.servercapes.TestPngs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CapeFolderTest {
    private static final byte[] VALID = TestPngs.solid(64, 32, 0xFFCC2222);
    private static final String BAD_NAME = ": the name may only use a-z, 0-9, _ and -, and must end in .png";

    @TempDir
    Path folder;

    private void put(String name, byte[] data) throws IOException {
        Files.write(folder.resolve(name), data);
    }

    private static List<String> ids(CapeFolder.Scan scan) {
        return List.copyOf(scan.catalog().capes().keySet());
    }

    @Test
    void loadsValidFilesInAlphabeticalOrder() throws IOException {
        put("wizard.png", VALID);
        put("a-b.png", VALID);
        put("a.png", VALID);
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(List.of("a", "a-b", "wizard"), ids(scan));
        assertEquals(List.of(), scan.problems());
        assertEquals(CapePng.sha256(VALID), scan.catalog().capes().get("wizard").hash());
    }

    @Test
    void anEmptyFolderIsValid() {
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(List.of(), ids(scan));
        assertEquals(List.of(), scan.problems());
        assertTrue(scan.catalog().folderReadable());
    }

    @Test
    void aMissingFolderIsAProblem() {
        CapeFolder.Scan scan = CapeFolder.read(folder.resolve("none"));
        assertEquals(List.of("The folder is missing or cannot be read"), scan.problems());
        assertFalse(scan.catalog().folderReadable());
    }

    @Test
    void ignoresAndCountsWhatIsNotACapePng() throws IOException {
        put("Thumbs.db", VALID);
        Files.createDirectory(folder.resolve("old.png"));
        put("wizard.png", VALID);
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(2, scan.ignored());
        assertEquals(List.of("wizard"), ids(scan));
        assertEquals(List.of(), scan.problems());
    }

    @Test
    void aWrongNameIsAProblemAndNotIgnored() throws IOException {
        put("Wizard.png", VALID);
        put("bingo.PNG", VALID);
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(List.of("Wizard.png" + BAD_NAME, "bingo.PNG" + BAD_NAME), scan.problems());
        assertEquals(0, scan.ignored());
        assertEquals(Set.of("bingo"), scan.catalog().skipped());
    }

    @Test
    void aTooBigFileIsRefused() throws IOException {
        put("wizard.png", Arrays.copyOf(VALID, 80 * 1024));
        assertEquals(List.of("wizard.png: must be at most 64 KiB, but is 80 KiB"),
                CapeFolder.read(folder).problems());
    }

    @Test
    void sizesAreRoundedUp() throws IOException {
        put("wizard.png", Arrays.copyOf(VALID, 65_537));
        assertEquals(List.of("wizard.png: must be at most 64 KiB, but is 65 KiB"),
                CapeFolder.read(folder).problems());
    }

    @Test
    void aFileOfExactly64KiBIsValid() throws IOException {
        put("wizard.png", Arrays.copyOf(VALID, 65_536));
        assertEquals(List.of(), CapeFolder.read(folder).problems());
    }

    @Test
    void aBrokenFileIsSkippedAndTheRestLoads() throws IOException {
        put("bad.png", "hello".getBytes(UTF_8));
        put("wizard.png", VALID);
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(List.of("wizard"), ids(scan));
        assertEquals(Set.of("bad"), scan.catalog().skipped());
        assertEquals(List.of("bad.png: not a PNG file"), scan.problems());
    }

    @Test
    void tooManyCapesKeepTheFirst256() throws IOException {
        for (int i = 0; i <= 256; i++) {
            put(String.format("c%03d.png", i), VALID);
        }
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(256, scan.catalog().capes().size());
        assertEquals(Set.of("c256"), scan.catalog().skipped());
        assertEquals(List.of("Too many capes: 257, the limit is 256"), scan.problems());
    }

    @Test
    void tooManyBytesKeepWhatFits() throws IOException {
        byte[] padded = Arrays.copyOf(VALID, 61_440);
        for (int i = 0; i < 40; i++) {
            put(String.format("c%02d.png", i), padded);
        }
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(IntStream.range(0, 34).mapToObj(i -> String.format("c%02d", i)).toList(), ids(scan));
        assertEquals(Set.of("c34", "c35", "c36", "c37", "c38", "c39"), scan.catalog().skipped());
        assertEquals(List.of("The capes are too large together: 2.4 MiB, the limit is 2 MiB"), scan.problems());
    }

    @Test
    void aSmallFileAfterTheTotalLimitStillFits() throws IOException {
        byte[] padded = Arrays.copyOf(VALID, 61_440);
        for (int i = 0; i < 40; i++) {
            put(String.format("c%02d.png", i), padded);
        }
        put("z.png", VALID);
        CapeFolder.Scan scan = CapeFolder.read(folder);
        assertEquals(35, scan.catalog().capes().size());
        assertTrue(scan.catalog().contains("z"));
        assertEquals(Set.of("c34", "c35", "c36", "c37", "c38", "c39"), scan.catalog().skipped());
    }
}

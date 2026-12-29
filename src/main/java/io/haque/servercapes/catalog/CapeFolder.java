package io.haque.servercapes.catalog;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/** Reads the cape folder. */
public final class CapeFolder {
    public static final int MAX_CAPES = 256;
    public static final int MAX_TOTAL_BYTES = 2 * 1024 * 1024;

    private static final String ENDING = ".png";
    private static final int KIB = 1024;
    private static final int MIB = 1024 * KIB;

    /** What could be loaded, every problem found, and how many entries were not cape files at all. */
    public record Scan(CapeCatalog catalog, List<String> problems, int ignored) {
    }

    private CapeFolder() {
    }

    public static Scan read(Path folder) {
        List<Path> files = new ArrayList<>();
        int ignored = 0;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
            for (Path entry : entries) {
                if (name(entry).toLowerCase(Locale.ROOT).endsWith(ENDING) && mayBeFile(entry)) {
                    files.add(entry);
                } else {
                    ignored++;
                }
            }
        } catch (IOException | DirectoryIteratorException e) {
            return new Scan(CapeCatalog.unreadable(), List.of("The folder is missing or cannot be read"), 0);
        }
        files.sort(Comparator.comparing(CapeFolder::id));

        SortedMap<String, Cape> capes = new TreeMap<>();
        Set<String> skipped = new HashSet<>();
        List<String> problems = new ArrayList<>();
        int valid = 0;
        long validBytes = 0;
        long keptBytes = 0;
        for (Path file : files) {
            String id = id(file);
            String problem;
            byte[] png = null;
            if (!CapeIds.isValid(id) || !name(file).endsWith(ENDING)) {
                problem = "the name may only use a-z, 0-9, _ and -, and must end in " + ENDING;
            } else {
                try (InputStream in = Files.newInputStream(file)) {
                    png = in.readNBytes(CapePng.MAX_BYTES + 1);
                    problem = png.length > CapePng.MAX_BYTES ? tooBig(Files.size(file)) : CapePng.problem(png);
                } catch (IOException e) {
                    problem = CapePng.DAMAGED;
                }
            }
            if (problem != null) {
                problems.add(name(file) + ": " + problem);
            } else {
                valid++;
                validBytes += png.length;
                if (capes.size() < MAX_CAPES && keptBytes + png.length <= MAX_TOTAL_BYTES) {
                    keptBytes += png.length;
                    capes.put(id, new Cape(id, png, CapePng.sha256(png)));
                    continue;
                }
            }
            if (CapeIds.isValid(id)) {
                skipped.add(id);
            }
        }
        if (valid > MAX_CAPES) {
            problems.add("Too many capes: " + valid + ", the limit is " + MAX_CAPES);
        }
        if (validBytes > MAX_TOTAL_BYTES) {
            // Rounded up, so a total just over the limit never reads as exactly the limit
            problems.add(String.format(Locale.ROOT, "The capes are too large together: %.1f MiB, the limit is %d MiB",
                    Math.ceil(validBytes * 10.0 / MIB) / 10, MAX_TOTAL_BYTES / MIB));
        }
        return new Scan(new CapeCatalog(capes, skipped, true), problems, ignored);
    }

    /** True also if that cannot be told, so that reading the file reports it and its ID is skipped. */
    private static boolean mayBeFile(Path entry) {
        try {
            // Not isRegularFile: it says false if the attributes cannot be read, which would clear that cape
            return Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isRegularFile();
        } catch (IOException e) {
            return true;
        }
    }

    private static String tooBig(long size) {
        return "must be at most " + CapePng.MAX_BYTES / KIB + " KiB, but is " + (size + KIB - 1) / KIB + " KiB";
    }

    private static String name(Path file) {
        return file.getFileName().toString();
    }

    /** The name without its ".png", in whatever case that is. */
    private static String id(Path file) {
        String name = name(file);
        return name.substring(0, name.length() - ENDING.length());
    }
}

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
import javax.annotation.Nullable;

public final class CapeFolder {
    public static final int MAX_CAPES = 256;
    public static final int MAX_TOTAL_BYTES = 2 * 1024 * 1024;

    private static final String ENDING = ".png";
    private static final int KIB = 1024;
    private static final int MIB = 1024 * KIB;

    /** What could be loaded, every problem found, and how many entries were not cape files at all. */
    public record Scan(CapeCatalog catalog, List<String> problems, int ignored) {
    }

    private record Listing(List<Path> files, int ignored) {
    }

    /** One file read and checked: the problem is null if it is a cape. */
    private record Checked(@Nullable byte[] png, @Nullable String problem) {
    }

    private CapeFolder() {
    }

    public static Scan read(Path folder) {
        Listing listing;
        try {
            listing = list(folder);
        } catch (IOException | DirectoryIteratorException e) {
            return new Scan(CapeCatalog.unreadable(), List.of("The folder is missing or cannot be read"), 0);
        }

        SortedMap<String, Cape> capes = new TreeMap<>();
        Set<String> skipped = new HashSet<>();
        List<String> problems = new ArrayList<>();
        int valid = 0;
        long validBytes = 0;
        long keptBytes = 0;
        for (Path file : listing.files()) {
            String id = id(file);
            Checked checked = check(file);
            byte[] png = checked.png();
            if (checked.problem() != null) {
                problems.add(name(file) + ": " + checked.problem());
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
            // Round up so 2.01 MiB isn't shown as 2.0
            problems.add(String.format(Locale.ROOT, "The capes are too large in total: %.1f MiB, the limit is %d MiB",
                    Math.ceil(validBytes * 10.0 / MIB) / 10, MAX_TOTAL_BYTES / MIB));
        }
        return new Scan(new CapeCatalog(capes, skipped, true), problems, listing.ignored());
    }

    /** The files that may be capes, sorted by ID, and how many other entries there are. */
    private static Listing list(Path folder) throws IOException {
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
        }
        files.sort(Comparator.comparing(CapeFolder::id));
        return new Listing(files, ignored);
    }

    private static Checked check(Path file) {
        if (!CapeIds.isValid(id(file)) || !name(file).endsWith(ENDING)) {
            return new Checked(null, "the name may only use a-z, 0-9, _ and -, and must end in " + ENDING);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] png = in.readNBytes(CapePng.MAX_BYTES + 1);
            return new Checked(png, png.length > CapePng.MAX_BYTES ? tooBig(Files.size(file)) : CapePng.problem(png));
        } catch (IOException e) {
            return new Checked(null, CapePng.DAMAGED);
        }
    }

    /** Unreadable entries count as files, so they are reported. */
    private static boolean mayBeFile(Path entry) {
        try {
            // Files.isRegularFile would hide read errors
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

    private static String id(Path file) {
        String name = name(file);
        return name.substring(0, name.length() - ENDING.length());
    }
}

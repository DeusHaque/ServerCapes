package io.haque.servercapes.catalog;

import java.util.regex.Pattern;

/** The rule for cape IDs, which are PNG file names without the extension. */
public final class CapeIds {
    private static final Pattern VALID = Pattern.compile("[a-z0-9_-]+");

    private CapeIds() {
    }

    public static boolean isValid(String id) {
        return VALID.matcher(id).matches();
    }
}

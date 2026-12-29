package io.haque.servercapes.storage;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.SYNC;
import static java.nio.file.StandardOpenOption.TRUNCATE_EXISTING;
import static java.nio.file.StandardOpenOption.WRITE;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

/**
 * Grants, selections and announcements of all players, kept in players.json.
 * Staff edit that file by hand, so anything a save would drop makes {@link #load} fail instead.
 */
public final class PlayerStore {
    private static final String PLAYERS = "players";
    private static final String GRANTS = "grants";
    private static final String EQUIPPED = "equipped";
    private static final String ANNOUNCED = "announced";

    private final Path file;
    private final Map<UUID, PlayerCapes> players = new TreeMap<>();
    private boolean changed;
    private boolean unsaved;

    private PlayerStore(Path file) {
        this.file = file;
    }

    /** A missing file is a fresh start. */
    public static PlayerStore load(Path file) throws IOException {
        PlayerStore store = new PlayerStore(file);
        if (Files.notExists(file)) {
            return store;
        }
        // Not lenient, and never JsonParser, which is. Gson skips a BOM by itself
        try (JsonReader in = new JsonReader(Files.newBufferedReader(file))) {
            try {
                store.read(in);
            } catch (IllegalStateException | IllegalArgumentException e) {
                throw new IOException(e.getMessage() + " at " + in.getPath(), e);
            }
        }
        return store;
    }

    public PlayerCapes get(UUID id) {
        return players.computeIfAbsent(id, key -> new PlayerCapes());
    }

    public SortedSet<String> grantedIds() {
        SortedSet<String> ids = new TreeSet<>();
        players.values().forEach(player -> ids.addAll(player.grants));
        return ids;
    }

    public void clearSelections(Predicate<String> gone) {
        for (PlayerCapes player : players.values()) {
            if (player.equipped != null && gone.test(player.equipped)) {
                player.equipped = null;
                markChanged();
            }
        }
    }

    public void markChanged() {
        changed = true;
    }

    public void saveIfChanged() throws IOException {
        if (changed) {
            changed = false;
            unsaved = true;
            write();
            unsaved = false;
        }
    }

    /** Also tries again what an earlier write could not save. */
    public void saveAtStop() throws IOException {
        changed |= unsaved;
        saveIfChanged();
    }

    private interface Field {
        void read(String key) throws IOException;
    }

    private static void readObject(JsonReader in, Field field) throws IOException {
        Set<String> seen = new HashSet<>();
        in.beginObject();
        while (in.hasNext()) {
            String key = in.nextName();
            if (!seen.add(key)) {
                throw new IOException("Repeated key at " + in.getPath());
            }
            field.read(key);
        }
        in.endObject();
    }

    private void read(JsonReader in) throws IOException {
        readObject(in, key -> {
            if (!key.equals(PLAYERS)) {
                throw unknownKey(in);
            }
            readObject(in, id -> readPlayer(in, id));
        });
        if (in.peek() != JsonToken.END_DOCUMENT) {
            throw new IOException("Text after the end at " + in.getPath());
        }
    }

    private void readPlayer(JsonReader in, String text) throws IOException {
        UUID id = UUID.fromString(text);
        // fromString also takes short forms such as 1-1-1-1-1
        if (!id.toString().equalsIgnoreCase(text)) {
            throw new IOException("Not a UUID at " + in.getPath());
        }
        PlayerCapes player = new PlayerCapes();
        if (players.put(id, player) != null) {
            throw new IOException("Repeated player at " + in.getPath());
        }
        readObject(in, key -> {
            switch (key) {
                case GRANTS -> readStrings(in, player.grants);
                case EQUIPPED -> player.equipped = readString(in);
                case ANNOUNCED -> readStrings(in, player.announced);
                default -> throw unknownKey(in);
            }
        });
    }

    private static void readStrings(JsonReader in, Set<String> into) throws IOException {
        in.beginArray();
        while (in.hasNext()) {
            into.add(readString(in));
        }
        in.endArray();
    }

    private static String readString(JsonReader in) throws IOException {
        // nextString alone would also take a number
        if (in.peek() != JsonToken.STRING) {
            throw new IOException("Not a string at " + in.getPath());
        }
        return in.nextString();
    }

    private static IOException unknownKey(JsonReader in) {
        return new IOException("Unknown key at " + in.getPath());
    }

    private void write() throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, toJson(), CREATE, TRUNCATE_EXISTING, WRITE, SYNC);
        if (Files.exists(file)) {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), REPLACE_EXISTING);
        }
        Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING);
    }

    private String toJson() {
        JsonObject all = new JsonObject();
        players.forEach((id, player) -> {
            if (player.isEmpty()) {
                return;
            }
            JsonObject json = new JsonObject();
            json.add(GRANTS, array(player.grants));
            if (player.equipped != null) {
                json.addProperty(EQUIPPED, player.equipped);
            }
            json.add(ANNOUNCED, array(player.announced));
            all.add(id.toString(), json);
        });
        JsonObject root = new JsonObject();
        root.add(PLAYERS, all);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    private static JsonArray array(Set<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }
}

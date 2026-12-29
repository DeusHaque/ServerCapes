package io.haque.servercapes.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlayerStoreTest {
    private static final UUID ALICE = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
    private static final UUID BOB = UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6");
    private static final String SPEC_EXAMPLE = """
            {
              "players": {
                "069a79f4-44e9-4726-a5be-fca90e38aaf5": {
                  "grants": ["bingo_2027"],
                  "equipped": "bingo_2027",
                  "announced": ["bingo_2027", "wizard"]
                }
              }
            }
            """;

    @TempDir
    Path folder;

    private Path file;

    @BeforeEach
    void setUp() {
        file = folder.resolve("players.json");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "{", "null", "[]", "{} {}",
            "{\"players\": []}",
            "{\"player\": {}}",
            "{\"players\": {\"Alice\": {}}}",
            "{\"players\": {\"1-1-1-1-1\": {}}}",
            "{\"players\": {\"069a79f4-44e9-4726-a5be-fca90e38aaf5\": {\"grants\": \"wizard\"}}}",
            "{\"players\": {\"069a79f4-44e9-4726-a5be-fca90e38aaf5\": {\"grants\": [7]}}}",
            "{\"players\": {\"069a79f4-44e9-4726-a5be-fca90e38aaf5\": {\"equipped\": null}}}",
            "{\"players\": {\"069a79f4-44e9-4726-a5be-fca90e38aaf5\": {\"grant\": [\"wizard\"]}}}",
            "{\"players\": {\"069a79f4-44e9-4726-a5be-fca90e38aaf5\": {}, \"069A79F4-44E9-4726-A5BE-FCA90E38AAF5\": {}}}",
            "{\"players\": {\"069a79f4-44e9-4726-a5be-fca90e38aaf5\": {\"grants\": [], \"grants\": [\"wizard\"]}}}"
    })
    void refusesTheWholeFileAndLeavesItAlone(String text) throws IOException {
        Files.writeString(file, text);
        assertThrows(IOException.class, () -> PlayerStore.load(file));
        assertEquals(text, Files.readString(file));
    }

    @Test
    void aMissingFileIsAFreshStart() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        assertTrue(store.get(ALICE).grants.isEmpty());
        assertFalse(Files.exists(file));
    }

    @Test
    void readsTheShapeFromTheSpec() throws IOException {
        Files.writeString(file, SPEC_EXAMPLE);
        assertSpecExample(PlayerStore.load(file));
    }

    @Test
    void acceptsAFileSavedWithABom() throws IOException {
        Files.writeString(file, "\uFEFF" + SPEC_EXAMPLE);
        assertSpecExample(PlayerStore.load(file));
    }

    private static void assertSpecExample(PlayerStore store) {
        PlayerCapes alice = store.get(ALICE);
        assertEquals(List.of("bingo_2027"), List.copyOf(alice.grants));
        assertEquals("bingo_2027", alice.equipped);
        assertEquals(List.of("bingo_2027", "wizard"), List.copyOf(alice.announced));
    }

    @Test
    void savesAndLoadsAgain() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE).grants.add("wizard");
        store.get(ALICE).equipped = "wizard";
        store.get(ALICE).announced.add("wizard");
        store.get(BOB).grants.add("bingo_2027");
        store.markChanged();
        store.saveIfChanged();

        PlayerStore loaded = PlayerStore.load(file);
        assertEquals(Set.of("wizard"), loaded.get(ALICE).grants);
        assertEquals("wizard", loaded.get(ALICE).equipped);
        assertEquals(Set.of("wizard"), loaded.get(ALICE).announced);
        assertEquals(Set.of("bingo_2027"), loaded.get(BOB).grants);
        assertNull(loaded.get(BOB).equipped);

        loaded.get(ALICE).equipped = null;
        loaded.markChanged();
        loaded.saveIfChanged();
        assertFalse(Files.readString(file).contains("equipped"));
    }

    @Test
    void writesNothingWithoutAChange() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE);
        store.saveIfChanged();
        assertFalse(Files.exists(file));
    }

    @Test
    void leavesOutPlayersWithoutData() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE);
        store.markChanged();
        store.saveIfChanged();
        assertFalse(Files.readString(file).contains(ALICE.toString()));
    }

    @Test
    void keepsOneBackupOfThePreviousFile() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE).grants.add("a");
        store.markChanged();
        store.saveIfChanged();
        store.get(ALICE).grants.add("b");
        store.markChanged();
        store.saveIfChanged();

        assertEquals(Set.of("a"), PlayerStore.load(folder.resolve("players.json.bak")).get(ALICE).grants);
        assertEquals(Set.of("a", "b"), PlayerStore.load(file).get(ALICE).grants);
        assertFalse(Files.exists(folder.resolve("players.json.tmp")));
    }

    @Test
    void aFailedWriteIsTriedAgainAtTheNextChange() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE).grants.add("wizard");
        store.markChanged();
        Path blocker = Files.createDirectory(folder.resolve("players.json.tmp"));
        assertThrows(IOException.class, store::saveIfChanged);
        Files.delete(blocker);
        store.get(BOB).grants.add("bingo_2027");
        store.markChanged();
        store.saveIfChanged();
        PlayerStore loaded = PlayerStore.load(file);
        assertEquals(Set.of("wizard"), loaded.get(ALICE).grants);
        assertEquals(Set.of("bingo_2027"), loaded.get(BOB).grants);
    }

    @Test
    void aFailedWriteIsTriedAgainAtStop() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE).grants.add("wizard");
        store.markChanged();
        Path blocker = Files.createDirectory(folder.resolve("players.json.tmp"));
        assertThrows(IOException.class, store::saveIfChanged);
        store.saveIfChanged(); // no change since, so no new try and no exception
        Files.delete(blocker);
        store.saveAtStop();
        assertEquals(Set.of("wizard"), PlayerStore.load(file).get(ALICE).grants);
    }

    @Test
    void clearsOnlySelectionsOfCapesThatAreGone() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE).grants.add("old");
        store.get(ALICE).equipped = "old";
        store.get(BOB).grants.add("wizard");
        store.get(BOB).equipped = "wizard";
        store.clearSelections("old"::equals);

        assertNull(store.get(ALICE).equipped);
        assertEquals(Set.of("old"), store.get(ALICE).grants);
        assertEquals("wizard", store.get(BOB).equipped);
        store.saveIfChanged();
        assertTrue(Files.exists(file));
    }

    @Test
    void listsAllGrantedIds() throws IOException {
        PlayerStore store = PlayerStore.load(file);
        store.get(ALICE).grants.addAll(List.of("wizard", "a"));
        store.get(BOB).grants.addAll(List.of("wizard", "bingo_2027"));
        assertEquals(List.of("a", "bingo_2027", "wizard"), List.copyOf(store.grantedIds()));
    }
}

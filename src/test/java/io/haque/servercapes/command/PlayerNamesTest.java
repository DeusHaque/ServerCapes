package io.haque.servercapes.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import org.junit.jupiter.api.Test;

class PlayerNamesTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);

    @Test
    void anOnlinePlayerWinsOverOfflineOnesWithThatName() {
        assertEquals(List.of(new GameProfile(A, "Bob")),
                PlayerNames.find("bob", Map.of(A, "Bob"), Map.of(A, "Bob", B, "Bob")));
    }

    @Test
    void anOfflineNameInAnotherCaseReturnsTheStoredSpelling() {
        assertEquals(List.of(new GameProfile(A, "Bob")), PlayerNames.find("bOB", Map.of(), Map.of(A, "Bob")));
    }

    @Test
    void twoOfflineMatchesReturnBoth() {
        List<GameProfile> found = PlayerNames.find("bob", Map.of(), Map.of(A, "Bob", B, "bob"));
        assertEquals(2, found.size());
        assertEquals(Set.of(new GameProfile(A, "Bob"), new GameProfile(B, "bob")), Set.copyOf(found));
    }

    @Test
    void aTypedUuidIsNotAName() {
        assertEquals(List.of(), PlayerNames.find(A.toString(), Map.of(), Map.of(A, "Bob")));
    }
}

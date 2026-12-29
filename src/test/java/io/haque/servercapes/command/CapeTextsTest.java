package io.haque.servercapes.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CapeTextsTest {
    @Test
    void usesTheSingularForOne() {
        assertEquals("Loaded 12 capes: 2 added, 1 changed, 1 removed.", CapeTexts.loaded(12, 2, 1, 1));
        assertEquals("Loaded 1 cape: 1 added, 0 changed, 0 removed.", CapeTexts.loaded(1, 1, 0, 0));
        assertEquals("Ignored 1 item that is not a cape PNG.", CapeTexts.ignored(1));
        assertEquals("Ignored 3 items that are not cape PNGs.", CapeTexts.ignored(3));
        assertEquals("Granted wizard to 1 player. 3 already had it.", CapeTexts.grantedSeveral("wizard", 1, 3));
        assertEquals("1 cape: wizard", CapeTexts.allCapes(List.of("wizard")));
    }

    @Test
    void leavesOutTheSecondSentenceIfItDoesNotApply() {
        assertEquals("Granted wizard to 12 players.", CapeTexts.grantedSeveral("wizard", 12, 0));
        assertEquals("Revoked wizard from 12 players.", CapeTexts.revokedSeveral("wizard", 12, 0));
        assertEquals("Revoked wizard from 12 players. 3 did not have it.", CapeTexts.revokedSeveral("wizard", 12, 3));
    }

    @Test
    void showsAtMostTenProblems() {
        List<String> problems = IntStream.rangeClosed(1, 14).mapToObj(i -> "p" + i).toList();
        List<String> lines = CapeTexts.reloadProblems(problems);
        assertEquals(12, lines.size());
        assertEquals("Nothing was changed. 14 problems in config/servercapes/capes:", lines.get(0));
        assertEquals("p10", lines.get(10));
        assertEquals("...and 4 more. See the server log.", lines.get(11));
        assertEquals(List.of("Nothing was changed. 1 problem in config/servercapes/capes:", "p1"),
                CapeTexts.reloadProblems(List.of("p1")));
    }

    @Test
    void writesNoneForEmptyValues() {
        assertEquals("Equipped: none", CapeTexts.equipped("none"));
        assertEquals("Permanent grants: none", CapeTexts.permanentGrants(List.of()));
        assertEquals("Through ranks: none", CapeTexts.throughRanks(List.of()));
    }
}

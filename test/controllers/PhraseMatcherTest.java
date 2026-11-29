package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import models.Document;
import models.Match;

/** Every example from the use case 2 requirements, one assertion each. */
class PhraseMatcherTest {

    private static boolean matches(String query, String text) {
        return PhraseMatcher.contains(new Document("t", text), PhraseMatcher.normalizeQuery(query));
    }

    @Test
    void ignoresCase() {
        assertTrue(matches("Computer Algorithm", "computer algorithm"));
        assertTrue(matches("cOmPuTeR aLgOrItHm", "COMPUTER ALGORITHM"));
    }

    @Test
    void spacesMustMatchExactly() {
        assertFalse(matches("Computer Algorithm", "Computer_Algorithm"));
        assertFalse(matches("Computer Algorithm", "Computer         Algorithm"));
        assertFalse(matches("Computer Algorithm", "Computer\nAlgorithm"));
        assertFalse(matches("Computer Algorithm", "ComputerAlgorithm"));
    }

    @Test
    void phraseMayBePrefixOrSuffixOfLongerText() {
        assertTrue(matches("Computer algorithm", "the computer algorithm"));
        assertTrue(matches("Computer algorithm", "randomized computer algorithms"));
        assertTrue(matches("Computer algorithm", "computer algorithm"));
    }

    @Test
    void partialWordsInsideThePhraseDoNotMatch() {
        assertFalse(matches("Computer Algorithms", "Computing Algorithms"));
        assertFalse(matches("Computer Algorithms", "Computer randomized algorithms"));
        assertFalse(matches("Computer Algorithms", "computer algorithm")); // query longer than text
    }

    @Test
    void surroundingWhitespaceOfQueryIsTrimmedButInnerSpacingKept() {
        assertEquals("computer algorithm", PhraseMatcher.normalizeQuery("  Computer Algorithm \t"));
        assertEquals("computer  algorithm", PhraseMatcher.normalizeQuery("Computer  Algorithm"));
        assertTrue(matches("  computer algorithm  ", "a computer algorithm."));
    }

    @Test
    void blankQueryMatchesNothing() {
        assertFalse(matches("", "anything"));
        assertFalse(matches("   ", "a b c"));
        assertFalse(matches(null, "anything"));
    }

    @Test
    void findAllReturnsPositionsInOriginalText() {
        Document d = new Document("t", "Big Data, big data and BIG DATA.");
        List<Match> m = PhraseMatcher.findAll(d, PhraseMatcher.normalizeQuery("big data"));
        assertEquals(List.of(new Match(0, 8), new Match(10, 18), new Match(23, 31)), m);
        assertEquals("BIG DATA", PhraseMatcher.matchedText(d, m.get(2)));
        assertEquals(3, PhraseMatcher.count(d, "big data"));
    }

    @Test
    void matchesDoNotOverlap() {
        Document d = new Document("t", "aaaa");
        assertEquals(List.of(new Match(0, 2), new Match(2, 4)), PhraseMatcher.findAll(d, "aa"));
        assertEquals(2, PhraseMatcher.count(d, "aa"));
    }

    @Test
    void contextIsAtMost40CharsEachSideAndSingleLine() {
        String before = "x".repeat(50) + "\n";
        String after = "\n" + "y".repeat(50);
        Document d = new Document("t", before + "Needle" + after);
        Match m = PhraseMatcher.findAll(d, "needle").get(0);
        String ctxBefore = PhraseMatcher.contextBefore(d, m);
        String ctxAfter = PhraseMatcher.contextAfter(d, m);
        assertEquals(40, ctxBefore.length());
        assertEquals(40, ctxAfter.length());
        assertTrue(ctxBefore.endsWith(" "));   // newline flattened to a space
        assertTrue(ctxAfter.startsWith(" "));
    }

    @Test
    void contextIsShorterAtDocumentEdges() {
        Document d = new Document("t", "abc Needle de");
        Match m = PhraseMatcher.findAll(d, "needle").get(0);
        assertEquals("abc ", PhraseMatcher.contextBefore(d, m));
        assertEquals(" de", PhraseMatcher.contextAfter(d, m));
    }
}

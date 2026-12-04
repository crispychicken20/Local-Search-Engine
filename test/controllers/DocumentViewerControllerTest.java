package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import models.Document;
import models.Match;

class DocumentViewerControllerTest {

    private final Document doc = new Document("Graphs", "graph graph graph");
    private final List<Match> three = List.of(new Match(0, 5), new Match(6, 11), new Match(12, 17));

    @Test
    void startsOnFirstMatchWithStatus() {
        DocumentViewerController viewer = new DocumentViewerController(doc, three);

        assertEquals(new Match(0, 5), viewer.current().orElseThrow());
        assertEquals("1 of 3 matches", viewer.statusText());
    }

    @Test
    void nextAndPreviousMoveThroughMatches() {
        DocumentViewerController viewer = new DocumentViewerController(doc, three);

        assertEquals(new Match(6, 11), viewer.next().orElseThrow());
        assertEquals(new Match(0, 5), viewer.previous().orElseThrow());
    }

    @Test
    void matchesReturnsAllMatchesInOrder() {
        assertEquals(three, new DocumentViewerController(doc, three).matches());
    }

    @Test
    void nextWrapsFromLastToFirst() {
        DocumentViewerController viewer = new DocumentViewerController(doc, three);
        viewer.next();
        viewer.next();

        assertEquals(new Match(0, 5), viewer.next().orElseThrow());
        assertEquals("1 of 3 matches", viewer.statusText());
    }

    @Test
    void noMatchesGivesEmptyAnswers() {
        DocumentViewerController viewer = new DocumentViewerController(doc, List.of());

        assertTrue(viewer.current().isEmpty());
        assertTrue(viewer.next().isEmpty());
        assertTrue(viewer.previous().isEmpty());
        assertEquals("No matches", viewer.statusText());
    }

    @Test
    void returnsTheDocumentItWasGiven() {
        assertSame(doc, new DocumentViewerController(doc, three).document());
    }

    @Test
    void matchPastTheEndOfTheTextIsRejected() {
        // "graph graph graph" has 17 characters, so [15, 20) runs past the end.
        List<Match> bad = List.of(new Match(15, 20));

        assertThrows(IllegalArgumentException.class,
                () -> new DocumentViewerController(doc, bad));
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class,
                () -> new DocumentViewerController(null, three));
        assertThrows(NullPointerException.class,
                () -> new DocumentViewerController(doc, null));
    }
}

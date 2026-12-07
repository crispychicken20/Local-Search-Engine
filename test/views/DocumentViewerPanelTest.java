package views;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import controllers.DocumentViewerController;
import controllers.FileDocumentExporter;
import controllers.SearchEngine;
import models.Document;
import models.Match;

/**
 * Tests the viewer by calling the methods the buttons call (onNext, onPrevious, startSave).
 * Nothing is clicked, so these tests run headless.
 */
class DocumentViewerPanelTest {

    @TempDir
    Path dir;

    private final Document doc = new Document("Graphs", "graph graph graph");
    private final List<Match> three = List.of(new Match(0, 5), new Match(6, 11), new Match(12, 17));

    @Test
    void firstMatchIsCurrentAndEveryMatchIsHighlighted() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, three), Runnable::run, new FileDocumentExporter());

        assertEquals(3, viewer.matchHighlightCount());
        assertEquals(0, viewer.currentHighlightStart());
        assertEquals("1 of 3 matches", viewer.statusText());
        assertTrue(viewer.navigationEnabled());
    }

    @Test
    void nextMovesTheCurrentHighlightWithoutAddingDuplicates() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, three), Runnable::run, new FileDocumentExporter());

        viewer.onNext();

        assertEquals(6, viewer.currentHighlightStart());
        assertEquals("2 of 3 matches", viewer.statusText());
        // The old current highlight was removed, so the yellow count is still one per match.
        assertEquals(3, viewer.matchHighlightCount());
    }

    @Test
    void previousWrapsFromFirstToLast() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, three), Runnable::run, new FileDocumentExporter());

        viewer.onPrevious();

        assertEquals(12, viewer.currentHighlightStart());
        assertEquals("3 of 3 matches", viewer.statusText());
    }

    @Test
    void nextWrapsFromLastToFirst() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, three), Runnable::run, new FileDocumentExporter());
        viewer.onNext();
        viewer.onNext();

        viewer.onNext();

        assertEquals(0, viewer.currentHighlightStart());
        assertEquals("1 of 3 matches", viewer.statusText());
    }

    @Test
    void noMatchesShowsStatusAndDisablesNavigation() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, List.of()), Runnable::run, new FileDocumentExporter());

        assertEquals(0, viewer.matchHighlightCount());
        assertEquals(-1, viewer.currentHighlightStart());
        assertEquals("No matches", viewer.statusText());
        assertFalse(viewer.navigationEnabled());
    }

    @Test
    void startSaveWritesTheDocumentTextToTheChosenFile() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Document copy = new Document("Copy", "graph copy, plain ASCII");
            DocumentViewerPanel viewer = new DocumentViewerPanel(
                    new DocumentViewerController(copy, List.of()), pool, new FileDocumentExporter());
            Path out = dir.resolve("saved.txt");

            Path saved = viewer.startSave(out).get();

            assertEquals(out, saved);
            assertArrayEquals("graph copy, plain ASCII".getBytes(StandardCharsets.US_ASCII),
                    Files.readAllBytes(out));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void startSaveFailsWithTheExporterErrorAndWritesNothing() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            // The euro sign is not ASCII, so the team's exporter refuses the document.
            Document priced = new Document("Price", "cost: €5");
            DocumentViewerPanel viewer = new DocumentViewerPanel(
                    new DocumentViewerController(priced, List.of()), pool, new FileDocumentExporter());
            Path out = dir.resolve("never.txt");

            ExecutionException e = assertThrows(ExecutionException.class,
                    () -> viewer.startSave(out).get());

            UncheckedIOException wrapped = assertInstanceOf(UncheckedIOException.class, e.getCause());
            assertInstanceOf(IOException.class, wrapped.getCause());
            assertFalse(Files.exists(out));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void largeDocumentLoadsWithoutBlockingTheEventThread() throws Exception {
        Document large = new Document("Large", "graph ".repeat(1000) + "x".repeat(1024 * 1024));
        var matches = SearchEngine.findMatches(large, "graph");
        AtomicReference<DocumentViewerPanel> panel = new AtomicReference<>();
        long start = System.nanoTime();
        SwingUtilities.invokeAndWait(() -> panel.set(new DocumentViewerPanel(
                new DocumentViewerController(large, matches), Runnable::run,
                new FileDocumentExporter())));
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1000);

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!panel.get().contentReady() && System.nanoTime() < deadline) {
            start = System.nanoTime();
            SwingUtilities.invokeAndWait(() -> { });
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1000);
        }
        assertTrue(panel.get().contentReady());
        assertEquals(matches.size(), panel.get().matchHighlightCount());
    }
}

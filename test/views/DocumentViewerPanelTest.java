package views;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import controllers.DocumentDownloader;
import controllers.DocumentViewerController;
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
                new DocumentViewerController(doc, three), new DocumentDownloader(Runnable::run));

        assertEquals(3, viewer.matchHighlightCount());
        assertEquals(0, viewer.currentHighlightStart());
        assertEquals("1 of 3 matches", viewer.statusText());
        assertTrue(viewer.navigationEnabled());
    }

    @Test
    void nextMovesTheCurrentHighlightWithoutAddingDuplicates() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, three), new DocumentDownloader(Runnable::run));

        viewer.onNext();

        assertEquals(6, viewer.currentHighlightStart());
        assertEquals("2 of 3 matches", viewer.statusText());
        // The old current highlight was removed, so the yellow count is still one per match.
        assertEquals(3, viewer.matchHighlightCount());
    }

    @Test
    void previousWrapsFromFirstToLast() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, three), new DocumentDownloader(Runnable::run));

        viewer.onPrevious();

        assertEquals(12, viewer.currentHighlightStart());
        assertEquals("3 of 3 matches", viewer.statusText());
    }

    @Test
    void nextWrapsFromLastToFirst() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, three), new DocumentDownloader(Runnable::run));
        viewer.onNext();
        viewer.onNext();

        viewer.onNext();

        assertEquals(0, viewer.currentHighlightStart());
        assertEquals("1 of 3 matches", viewer.statusText());
    }

    @Test
    void noMatchesShowsStatusAndDisablesNavigation() {
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, List.of()), new DocumentDownloader(Runnable::run));

        assertEquals(0, viewer.matchHighlightCount());
        assertEquals(-1, viewer.currentHighlightStart());
        assertEquals("No matches", viewer.statusText());
        assertFalse(viewer.navigationEnabled());
    }

    @Test
    void startSaveWritesTheDocumentBytesToTheChosenFile() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            // Every byte from 0 to 255 in one document, so a lossy save would show up.
            byte[] original = new byte[256];
            for (int i = 0; i < 256; i++) {
                original[i] = (byte) i;
            }
            Document binary = new Document("Bytes",
                    new String(original, StandardCharsets.ISO_8859_1));
            DocumentViewerPanel viewer = new DocumentViewerPanel(
                    new DocumentViewerController(binary, List.of()), new DocumentDownloader(pool));
            Path out = dir.resolve("saved.bin");

            Path saved = viewer.startSave(out).get();

            assertEquals(out, saved);
            assertArrayEquals(original, Files.readAllBytes(out));
        } finally {
            pool.shutdownNow();
        }
    }
}

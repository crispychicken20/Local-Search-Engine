package views;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import controllers.FileDocumentExporter;
import controllers.SearchEngine;
import models.Document;

/**
 * Tests the search tab by calling the methods the tab calls (runSearch, chooseDocument). Nothing
 * is clicked, so these tests run headless.
 *
 * <p>
 * Each test waits for the event thread with {@code invokeAndWait}, which runs after every
 * {@code invokeLater} posted before it.
 */
class SearchTabPanelTest {

    private final Document graphs = new Document("Graphs", "graph theory and graph search");
    private final Document cooking = new Document("Cooking", "bake bread slowly");
    private final Document sorting = new Document("Sorting", "a graph of sorting");
    private final List<Document> all = List.of(graphs, cooking, sorting);

    /** Records what the tab opens: the tab name and the viewer it shows. */
    private final List<String> openedNames = new ArrayList<>();
    private final List<JComponent> openedTabs = new ArrayList<>();
    private final BiConsumer<String, JComponent> opener = (name, content) -> {
        openedNames.add(name);
        openedTabs.add(content);
    };

    private static void flushEventThread() throws Exception {
        SwingUtilities.invokeAndWait(() -> { });
    }

    @Test
    void dropdownListsOnlyTheDocumentsThatMatch() throws Exception {
        SearchTabPanel tab = new SearchTabPanel("graph", all,
                new SearchEngine(Runnable::run), Runnable::run, new FileDocumentExporter(), opener);

        tab.runSearch().get();
        flushEventThread();

        assertEquals(2, tab.choiceCount());
        assertEquals("Graphs", tab.choiceTitle(0));
        assertEquals("Sorting", tab.choiceTitle(1));
        assertTrue(tab.statusText().startsWith("2 documents match"));
    }

    @Test
    void noMatchesLeavesTheDropdownEmpty() throws Exception {
        SearchTabPanel tab = new SearchTabPanel("zebra", all,
                new SearchEngine(Runnable::run), Runnable::run, new FileDocumentExporter(), opener);

        tab.runSearch().get();
        flushEventThread();

        assertEquals(0, tab.choiceCount());
        assertTrue(tab.statusText().startsWith("0 documents match"));
    }

    @Test
    void choosingADocumentOpensItsViewerUnderTheSearchTerm() throws Exception {
        SearchTabPanel tab = new SearchTabPanel("graph", all,
                new SearchEngine(Runnable::run), Runnable::run, new FileDocumentExporter(), opener);
        tab.runSearch().get();
        flushEventThread();

        tab.chooseDocument(graphs);
        flushEventThread();

        assertEquals(List.of("graph"), openedNames);
        DocumentViewerPanel viewer = assertInstanceOf(DocumentViewerPanel.class, openedTabs.get(0));
        // "Graphs" has two occurrences of "graph", so the viewer starts on the first of two.
        assertEquals("1 of 2 matches", viewer.statusText());
    }

    @Test
    void anEarlierChoiceThatFinishesLastIsDiscarded() throws Exception {
        // A queued executor lets the test decide the order in which the lookups finish.
        Queue<Runnable> queued = new ConcurrentLinkedQueue<>();
        SearchTabPanel tab = new SearchTabPanel("graph", all,
                new SearchEngine(queued::add), Runnable::run, new FileDocumentExporter(), opener);

        // 1. Run the search, which fills the dropdown.
        tab.runSearch();
        queued.poll().run();
        flushEventThread();

        // 2. The user picks Graphs, then Sorting, before either lookup has finished.
        tab.chooseDocument(graphs);
        tab.chooseDocument(sorting);

        // 3. Finish the lookups in order: Graphs first (now stale), then Sorting.
        while (!queued.isEmpty()) {
            queued.poll().run();
        }
        flushEventThread();

        // 4. Only Sorting's viewer opens. Its single match gives "1 of 1 match".
        assertEquals(1, openedTabs.size());
        DocumentViewerPanel viewer = assertInstanceOf(DocumentViewerPanel.class, openedTabs.get(0));
        assertEquals("1 of 1 match", viewer.statusText());
    }
}

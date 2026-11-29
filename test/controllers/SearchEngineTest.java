package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import models.Document;
import models.Match;
import models.SearchOutcome;
import models.SearchResult;

class SearchEngineTest {

    private static Document resource(String title, String name) throws IOException {
        try (InputStream in = SearchEngineTest.class.getResourceAsStream("/data/" + name)) {
            assertNotNull(in, "missing test file " + name);
            return new Document(title, new String(in.readAllBytes(), StandardCharsets.ISO_8859_1));
        }
    }

    private static List<Document> corpus() throws IOException {
        return List.of(
                resource("Sorting Notes", "sorting.txt"),
                resource("Graphs", "graphs.txt"),
                resource("Cooking", "cooking.txt"));
    }

    @Test
    void returnsOnlyDocumentsContainingThePhraseSortedByTitle() throws IOException {
        SearchOutcome out = SearchEngine.search("Computer Algorithm", corpus());
        assertEquals("computer algorithm", out.query());
        assertEquals(3, out.documentsSearched());
        assertEquals(List.of("Graphs", "Sorting Notes"),
                out.results().stream().map(SearchResult::title).toList());
    }

    @Test
    void resultCarriesCountAndContextOfFirstMatch() throws IOException {
        SearchResult r = SearchEngine.search("computer algorithm", corpus()).results().stream()
                .filter(x -> x.title().equals("Sorting Notes")).findFirst().orElseThrow();
        assertEquals(3, r.matchCount());
        assertEquals("computer algorithm", r.matchedText().toLowerCase());
        assertTrue(r.before().length() <= 40);
        assertTrue(r.after().length() <= 40);
        assertTrue(r.context().contains(r.matchedText()));
    }

    @Test
    void noMatchesGivesEmptyOutcome() throws IOException {
        assertTrue(SearchEngine.search("Computing Algorithms", corpus()).isEmpty());
        assertTrue(SearchEngine.search("   ", corpus()).isEmpty());
    }

    @Test
    void findMatchesGivesHighlightPositions() throws IOException {
        Document d = resource("Sorting Notes", "sorting.txt");
        List<Match> m = SearchEngine.findMatches(d, "Computer Algorithm");
        assertEquals(3, m.size());
        for (Match x : m) {
            assertEquals("computer algorithm",
                    d.text().substring(x.start(), x.end()).toLowerCase());
        }
    }

    @Test
    void asyncSearchRunsOffTheCallingThread() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Thread caller = Thread.currentThread();
            Thread[] worker = new Thread[1];
            SearchOutcome out = new SearchEngine(r -> pool.execute(() -> {
                worker[0] = Thread.currentThread();
                r.run();
            })).searchAsync("graph", corpus()).get(5, TimeUnit.SECONDS);
            assertNotSame(caller, worker[0]);
            assertEquals(List.of("Graphs"), out.results().stream().map(SearchResult::title).toList());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void cancellationStopsTheScan() {
        List<Document> docs = List.of(new Document("a", "x"), new Document("b", "x"));
        assertThrows(CancellationException.class,
                () -> SearchEngine.search("x", docs, () -> true));
    }

    @Test
    void searchesSeveralMegabytesQuickly() {
        // ~20 MB corpus: 10 documents of ~2 MB, phrase near the end of one of them.
        String filler = "the quick brown fox jumps over the lazy dog. ".repeat(45_000);
        List<Document> docs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String tail = i == 7 ? " a Randomized Computer Algorithms paper" : "";
            docs.add(new Document("doc" + i, filler + tail));
        }
        SearchOutcome out = SearchEngine.search("computer algorithm", docs);
        assertEquals(List.of("doc7"), out.results().stream().map(SearchResult::title).toList());
        assertTrue(out.elapsedMillis() < 1000, "search took " + out.elapsedMillis() + " ms");
    }
}

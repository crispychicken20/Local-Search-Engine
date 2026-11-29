package controllers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

import models.Document;
import models.Match;
import models.SearchOutcome;
import models.SearchResult;

/**
 * Runs a query against a set of documents and returns the documents that contain it
 * (use case 2), and the exact match positions inside one document for highlighting
 * (use case 4).
 *
 * <p>The synchronous methods do the work on the calling thread; the {@code *Async} methods
 * run on the supplied executor so the GUI never blocks — the view only has to hop back to
 * the EDT (e.g. {@code SwingUtilities.invokeLater}) when the future completes.
 */
public final class SearchEngine {

    /** Results are listed by title, case-insensitively, ties broken by exact title. */
    public static final Comparator<SearchResult> BY_TITLE =
            Comparator.comparing(SearchResult::title, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(SearchResult::title);

    private final Executor executor;

    public SearchEngine(Executor executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /** Searches on the engine's executor. Cancelling the future stops the scan early. */
    public CompletableFuture<SearchOutcome> searchAsync(String rawQuery,
                                                        Collection<Document> documents) {
        List<Document> snapshot = List.copyOf(documents); // caller may keep modifying theirs
        CompletableFuture<SearchOutcome> future = new CompletableFuture<>();
        executor.execute(() -> {
            try {
                future.complete(search(rawQuery, snapshot, future::isCancelled));
            } catch (CancellationException e) {
                future.cancel(false);
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    /** Finds the highlight positions for one document on the engine's executor. */
    public CompletableFuture<List<Match>> findMatchesAsync(Document doc, String rawQuery) {
        return CompletableFuture.supplyAsync(() -> findMatches(doc, rawQuery), executor);
    }

    /** Synchronous search; see {@link PhraseMatcher} for the matching rules. */
    public static SearchOutcome search(String rawQuery, Collection<Document> documents) {
        return search(rawQuery, documents, () -> false);
    }

    /**
     * Synchronous search that checks {@code cancelled} between documents.
     *
     * @throws CancellationException if {@code cancelled} returns true mid-scan
     */
    public static SearchOutcome search(String rawQuery, Collection<Document> documents,
                                       BooleanSupplier cancelled) {
        long t0 = System.nanoTime();
        String query = PhraseMatcher.normalizeQuery(rawQuery);
        List<SearchResult> results = new ArrayList<>();
        if (!query.isEmpty()) {
            for (Document doc : documents) {
                if (cancelled.getAsBoolean()) {
                    throw new CancellationException("search cancelled: " + query);
                }
                SearchResult r = match(doc, query);
                if (r != null) {
                    results.add(r);
                }
            }
            results.sort(BY_TITLE);
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        return new SearchOutcome(query, results, documents.size(), ms);
    }

    /**
     * Checks one document against an already-normalized query.
     *
     * @return the result row for the document, or null if the phrase does not occur
     */
    public static SearchResult match(Document doc, String normalizedQuery) {
        int first = PhraseMatcher.indexOf(doc, normalizedQuery, 0);
        if (first < 0) {
            return null;
        }
        Match m = new Match(first, first + normalizedQuery.length());
        return new SearchResult(doc,
                PhraseMatcher.count(doc, normalizedQuery),
                m,
                PhraseMatcher.contextBefore(doc, m),
                PhraseMatcher.matchedText(doc, m),
                PhraseMatcher.contextAfter(doc, m));
    }

    /** All match positions of the (raw) query in one document, in order. */
    public static List<Match> findMatches(Document doc, String rawQuery) {
        return PhraseMatcher.findAll(doc, PhraseMatcher.normalizeQuery(rawQuery));
    }
}

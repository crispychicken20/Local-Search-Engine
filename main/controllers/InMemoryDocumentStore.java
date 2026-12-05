package controllers;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import models.Document;

/**
 * A {@link DocumentStore} that keeps everything in a map.
 *
 * <p>The map is a {@link ConcurrentHashMap} because the store may be read from an executor
 * thread while the event thread imports or replaces a document. Each read works on a snapshot
 * of the map, so a caller never sees a half-finished {@code put}.
 */
public final class InMemoryDocumentStore implements DocumentStore {

    /**
     * Orders titles case-insensitively, with the exact title as the tie-breaker so two titles
     * that differ only by case still have a fixed order.
     */
    private static final Comparator<Document> BY_TITLE =
            Comparator.comparing(Document::title, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Document::title);

    private final ConcurrentHashMap<String, Document> byTitle = new ConcurrentHashMap<>();

    @Override
    public void put(Document doc) {
        Objects.requireNonNull(doc, "doc");
        // Keyed by title, so a second put with the same title replaces the first.
        byTitle.put(doc.title(), doc);
    }

    @Override
    public Optional<Document> find(String title) {
        Objects.requireNonNull(title, "title");
        return Optional.ofNullable(byTitle.get(title));
    }

    @Override
    public List<Document> allSortedByTitle() {
        return byTitle.values().stream().sorted(BY_TITLE).toList();
    }
}

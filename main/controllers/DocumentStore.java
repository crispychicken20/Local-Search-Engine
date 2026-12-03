package controllers;

import java.util.List;
import java.util.Optional;

import models.Document;

/**
 * Holds the imported documents, keyed by title.
 *
 * <p>The viewer and the search tab only need to look documents up, so this interface stays
 * small. The in-memory implementation is a stand-in: cases 1 and 3 (import and manage) replace
 * it with the real store without changing the callers.
 */
public interface DocumentStore {

    /**
     * Adds a document, replacing any existing document with the same title.
     *
     * <p>Replacing by title (rather than rejecting duplicates) matches how a re-import of the
     * same file should behave: the newest copy wins.
     *
     * @param doc the document to store; must not be null
     * @throws NullPointerException if {@code doc} is null
     */
    void put(Document doc);

    /**
     * Looks up a document by its exact title.
     *
     * @param title the title to find; must not be null
     * @return the stored document, or empty if none has that title
     * @throws NullPointerException if {@code title} is null
     */
    Optional<Document> find(String title);

    /**
     * Returns every stored document, sorted by title case-insensitively.
     *
     * <p>The returned list is a snapshot. Later {@link #put} calls do not change it.
     *
     * @return an unmodifiable list, possibly empty
     */
    List<Document> allSortedByTitle();
}

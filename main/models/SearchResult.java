package models;

/**
 * A document that matched a query (use case 2).
 *
 * @param document     the matching document
 * @param matchCount   how many times the query occurs in the document
 * @param firstMatch   position of the first occurrence
 * @param before       up to 40 characters immediately before the first match
 * @param matchedText  the first match as written in the document (original casing)
 * @param after        up to 40 characters immediately after the first match
 */
public record SearchResult(Document document, int matchCount, Match firstMatch,
                           String before, String matchedText, String after) {

    public String title() {
        return document.title();
    }

    /** {@code before + matchedText + after} on one line, ready for a table cell. */
    public String context() {
        return before + matchedText + after;
    }
}

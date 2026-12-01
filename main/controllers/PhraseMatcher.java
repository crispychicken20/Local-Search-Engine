package controllers;

import java.util.ArrayList;
import java.util.List;

import models.AsciiText;
import models.Document;
import models.Match;

/**
 * Detects a query phrase inside a document. This is the core of use cases 2 and 4.
 *
 * <p>Matching rules (from the requirements):
 * <ul>
 *   <li>Case is ignored: {@code "computer ALGORITHM"} finds {@code "Computer Algorithm"}.</li>
 *   <li>Spaces must match exactly: {@code "Computer Algorithm"} does NOT find
 *       {@code "Computer_Algorithm"} or {@code "Computer      Algorithm"}.</li>
 *   <li>The phrase may sit inside longer text, so {@code "Computer algorithm"} finds
 *       {@code "the computer algorithm"} and {@code "randomized computer algorithms"}.</li>
 *   <li>Every character of the query must appear, in order, contiguously, so
 *       {@code "Computer Algorithms"} does NOT find {@code "Computing Algorithms"} or
 *       {@code "Computer randomized algorithms"}.</li>
 * </ul>
 * Those four rules together are exactly a case-insensitive substring match of the whole
 * phrase, which is what this class implements. Only leading/trailing whitespace of the
 * query is trimmed (an accidental trailing space should not make a query miss).
 *
 * <p>All methods are stateless and thread-safe.
 */
public final class PhraseMatcher {

    /** Characters of context shown on each side of a match in the results table. */
    public static final int CONTEXT_CHARS = 40;

    private PhraseMatcher() {
    }

    /**
     * Turns raw user input into the form used for matching: surrounding whitespace removed,
     * ASCII letters lower-cased, inner spacing left untouched.
     *
     * @return the normalized query, or an empty string if the input is null/blank
     */
    public static String normalizeQuery(String rawQuery) {
        if (rawQuery == null) {
            return "";
        }
        return AsciiText.toLowerAscii(rawQuery.strip());
    }

    /** @return index of the first match at or after {@code fromIndex}, or -1 if none. */
    public static int indexOf(Document doc, String normalizedQuery, int fromIndex) {
        if (normalizedQuery.isEmpty()) {
            return -1;
        }
        return doc.searchText().indexOf(normalizedQuery, Math.max(0, fromIndex));
    }

    /** @return true if the document contains the phrase at least once. */
    public static boolean contains(Document doc, String normalizedQuery) {
        return indexOf(doc, normalizedQuery, 0) >= 0;
    }

    /**
     * Finds every occurrence of the phrase, left to right. Occurrences do not overlap
     * (searching {@code "aa"} in {@code "aaaa"} gives 2 matches, not 3) so that highlights
     * never sit on top of each other and "next match" always moves forward.
     */
    public static List<Match> findAll(Document doc, String normalizedQuery) {
        List<Match> matches = new ArrayList<>();
        if (normalizedQuery.isEmpty()) {
            return matches;
        }
        String text = doc.searchText();
        int len = normalizedQuery.length();
        int i = text.indexOf(normalizedQuery);
        while (i >= 0) {
            matches.add(new Match(i, i + len));
            i = text.indexOf(normalizedQuery, i + len);
        }
        return matches;
    }

    /** Same counting rule as {@link #findAll} without allocating the match list. */
    public static int count(Document doc, String normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            return 0;
        }
        String text = doc.searchText();
        int len = normalizedQuery.length();
        int n = 0;
        int i = text.indexOf(normalizedQuery);
        while (i >= 0) {
            n++;
            i = text.indexOf(normalizedQuery, i + len);
        }
        return n;
    }

    /** Up to {@link #CONTEXT_CHARS} characters before the match, line breaks flattened. */
    public static String contextBefore(Document doc, Match match) {
        int from = Math.max(0, match.start() - CONTEXT_CHARS);
        return AsciiText.flattenWhitespace(doc.text().substring(from, match.start()));
    }

    /** Up to {@link #CONTEXT_CHARS} characters after the match, line breaks flattened. */
    public static String contextAfter(Document doc, Match match) {
        int to = Math.min(doc.length(), match.end() + CONTEXT_CHARS);
        return AsciiText.flattenWhitespace(doc.text().substring(match.end(), to));
    }

    /** The matched characters in the document's original casing. */
    public static String matchedText(Document doc, Match match) {
        return doc.text().substring(match.start(), match.end());
    }
}

package controllers;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import models.Document;
import models.Match;

/**
 * Holds one document and its matches for the document viewer (use case 4).
 *
 * <p>The controller has no Swing code. The viewer panel calls it for the current match and
 * for Previous and Next, then draws the result. Navigation is delegated to
 * {@link MatchNavigator}, so the wrap-around rule lives in one place.
 *
 * <p>Not thread-safe; it is meant to be created and used on the event thread.
 */
public final class DocumentViewerController {

    private final Document document;
    private final MatchNavigator navigator;

    /**
     * @param document the document being read; must not be null
     * @param matches  the matches to highlight, in document order; must not be null
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if a match lies outside the document's text
     */
    public DocumentViewerController(Document document, List<Match> matches) {
        this.document = Objects.requireNonNull(document, "document");
        Objects.requireNonNull(matches, "matches");
        // Check the ranges here. A match past the end of the text would only fail later,
        // inside the Swing highlighter, where the error is harder to trace.
        for (Match m : matches) {
            if (m.end() > document.length()) {
                throw new IllegalArgumentException(
                        "match " + m + " is past the end of " + document.title());
            }
        }
        this.navigator = new MatchNavigator(matches);
    }

    /** @return the document being read */
    public Document document() {
        return document;
    }

    /** @return every match in document order, so the viewer can highlight them all */
    public List<Match> matches() {
        return navigator.matches();
    }

    /** @return the match the viewer should show now, or empty if there are no matches */
    public Optional<Match> current() {
        return navigator.current();
    }

    /**
     * Moves to the next match, wrapping from the last to the first.
     *
     * @return the match to highlight, or empty if there are no matches
     */
    public Optional<Match> next() {
        return navigator.next();
    }

    /**
     * Moves to the previous match, wrapping from the first to the last.
     *
     * @return the match to highlight, or empty if there are no matches
     */
    public Optional<Match> previous() {
        return navigator.previous();
    }

    /** @return the status label text, such as "3 of 17 matches" or "No matches" */
    public String statusText() {
        return navigator.statusText();
    }
}

package models;

import java.util.Objects;

/**
 * An imported, immutable text document.
 *
 * <p>Besides the original text, the document keeps a pre-computed "search form" of the text
 * (ASCII lower-cased, same length as the original). Computing it once at import time means a
 * search never has to lower-case megabytes of text again, and because the length is unchanged,
 * an index found in the search form is also the correct index in the original text — which is
 * what the viewer needs for highlighting.
 */
public final class Document {

    private final String title;
    private final String text;
    private final String searchText;

    public Document(String title, String text) {
        this.title = Objects.requireNonNull(title, "title");
        this.text = Objects.requireNonNull(text, "text");
        this.searchText = AsciiText.toLowerAscii(text);
    }

    public String title() {
        return title;
    }

    /** The original text, exactly as imported. */
    public String text() {
        return text;
    }

    /** Lower-cased copy of {@link #text()} with identical length and character positions. */
    public String searchText() {
        return searchText;
    }

    public int length() {
        return text.length();
    }

    @Override
    public String toString() {
        return title;
    }
}

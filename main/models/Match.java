package models;

/**
 * One occurrence of a query inside a document: characters {@code [start, end)}.
 * Positions refer to the original document text, so they can be passed straight to a
 * Swing {@code Highlighter}.
 */
public record Match(int start, int end) {

    public Match {
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("bad match range [" + start + ", " + end + ")");
        }
    }

    public int length() {
        return end - start;
    }
}

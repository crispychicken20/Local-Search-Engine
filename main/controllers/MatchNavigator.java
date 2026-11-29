package controllers;

import java.util.List;
import java.util.Optional;

import models.Match;

/**
 * Keeps track of the "current" match for the Previous / Next buttons of the document viewer
 * (use case 4). Navigation is circular: Next on the last match goes back to the first one,
 * Previous on the first match goes to the last one — the same as the browser's find bar.
 *
 * <p>Not thread-safe; it is meant to be owned and used by the viewer on the EDT.
 */
public final class MatchNavigator {

    private final List<Match> matches;
    private int current;

    public MatchNavigator(List<Match> matches) {
        this.matches = List.copyOf(matches);
        this.current = this.matches.isEmpty() ? -1 : 0;
    }

    public int count() {
        return matches.size();
    }

    public List<Match> matches() {
        return matches;
    }

    /** Zero-based index of the current match, or -1 if there are no matches. */
    public int currentIndex() {
        return current;
    }

    public Optional<Match> current() {
        return current < 0 ? Optional.empty() : Optional.of(matches.get(current));
    }

    /** Moves to the next match, wrapping around to the first. */
    public Optional<Match> next() {
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        current = (current + 1) % matches.size();
        return current();
    }

    /** Moves to the previous match, wrapping around to the last. */
    public Optional<Match> previous() {
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        current = (current - 1 + matches.size()) % matches.size();
        return current();
    }

    /** Text for the viewer's status label, e.g. "3 of 17 matches" or "No matches". */
    public String statusText() {
        if (matches.isEmpty()) {
            return "No matches";
        }
        return (current + 1) + " of " + matches.size()
                + (matches.size() == 1 ? " match" : " matches");
    }
}

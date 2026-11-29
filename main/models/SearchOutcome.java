package models;

import java.util.List;

/**
 * Everything a search produced: the normalized query, matching documents sorted by title,
 * how many documents were scanned and how long it took.
 */
public record SearchOutcome(String query, List<SearchResult> results,
                            int documentsSearched, long elapsedMillis) {

    public SearchOutcome {
        results = List.copyOf(results);
    }

    public boolean isEmpty() {
        return results.isEmpty();
    }
}

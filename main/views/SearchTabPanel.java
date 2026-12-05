package views;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import controllers.DocumentExporter;
import controllers.DocumentViewerController;
import controllers.LatestRequest;
import controllers.SearchEngine;
import models.Document;
import models.Match;
import models.SearchOutcome;
import models.SearchResult;

/**
 * The content of one search tab (use case 2 with the viewer from use case 4).
 *
 * <p>
 * The tab runs the search when {@link #runSearch()} is called, and fills a dropdown with the
 * documents that match. Picking a document opens its viewer in a new tab named with the search
 * term, through the {@code opener} (normally {@code MainFrame::openSearchTab}).
 *
 * <p>
 * Every method that touches Swing runs on the event thread. The search and the match finding
 * run on the engine's executor, and their results come back with
 * {@code SwingUtilities.invokeLater}.
 */
public final class SearchTabPanel extends JPanel {

    private final String query;
    private final List<Document> documents;
    private final SearchEngine engine;
    private final Executor viewerExecutor;
    private final DocumentExporter exporter;
    private final BiConsumer<String, JComponent> opener;

    // Guards each dropdown choice: only the newest choice may open a viewer.
    private final LatestRequest latestChoice = new LatestRequest();

    private final JComboBox<Document> choices = new JComboBox<>();
    private final JLabel status = new JLabel("Searching...");

    // True while the dropdown is being refilled. Refilling changes the selection, and that
    // must not be mistaken for the user picking a document.
    private boolean populating;

    /**
     * Builds the tab. Call {@link #runSearch()} after the tab is added to the frame.
     *
     * @param query     the search term as typed; also the name of the tabs it opens
     * @param documents the documents to search; copied, so later changes do not affect the tab
     * @param engine    runs the search and the match finding
     * @param viewerExecutor runs the file checks and saves of the viewers this tab opens
     * @param exporter  writes a document when a viewer's Download is used
     * @param opener    opens a new tab: {@code (searchTerm, content)}
     * @throws NullPointerException if an argument is null
     */
    public SearchTabPanel(String query, Collection<Document> documents, SearchEngine engine,
                          Executor viewerExecutor, DocumentExporter exporter,
                          BiConsumer<String, JComponent> opener) {
        this.query = Objects.requireNonNull(query, "query");
        this.documents = List.copyOf(Objects.requireNonNull(documents, "documents"));
        this.engine = Objects.requireNonNull(engine, "engine");
        this.viewerExecutor = Objects.requireNonNull(viewerExecutor, "viewerExecutor");
        this.exporter = Objects.requireNonNull(exporter, "exporter");
        this.opener = Objects.requireNonNull(opener, "opener");

        setLayout(new BorderLayout());
        choices.setEnabled(false);
        choices.addActionListener(e -> {
            if (!populating && choices.getSelectedItem() instanceof Document doc) {
                chooseDocument(doc);
            }
        });

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Open a match:"));
        top.add(choices);
        top.add(status);
        add(top, BorderLayout.NORTH);
    }

    /**
     * Starts the search on the engine's executor. The dropdown fills in when it finishes.
     *
     * @return a future that completes after the dropdown has been filled, or completes
     *         exceptionally if the search failed
     */
    public CompletableFuture<SearchOutcome> runSearch() {
        return engine.searchAsync(query, documents)
                .whenComplete((outcome, error) ->
                        SwingUtilities.invokeLater(() -> showOutcome(outcome, error)));
    }

    /**
     * Opens the viewer for one document. Called when the user picks a document in the dropdown.
     *
     * @param doc a document from the dropdown
     */
    void chooseDocument(Document doc) {
        // The ticket is taken on the event thread, before the work starts, so the newest
        // pick always has the highest ticket.
        long ticket = latestChoice.begin();
        engine.findMatchesAsync(doc, query).whenComplete((matches, error) ->
                SwingUtilities.invokeLater(() -> showViewer(ticket, doc, matches, error)));
    }

    /**
     * Fills the dropdown with the matching documents. Runs on the event thread.
     *
     * @param outcome the search result, or null if the search failed
     * @param error   the failure, or null if the search succeeded
     */
    private void showOutcome(SearchOutcome outcome, Throwable error) {
        if (error != null) {
            status.setText("Search failed: " + cause(error).getMessage());
            return;
        }
        populating = true;
        try {
            choices.removeAllItems();
            for (SearchResult r : outcome.results()) {
                choices.addItem(r.document());
            }
            // Clear the automatic selection, so picking the first match is a real choice.
            choices.setSelectedIndex(-1);
        } finally {
            populating = false;
        }
        choices.setEnabled(!outcome.isEmpty());
        status.setText(summary(outcome));
    }

    /**
     * Opens the viewer tab for a finished match lookup, unless a newer pick has begun.
     *
     * @param ticket  the ticket taken when this document was picked
     * @param doc     the picked document
     * @param matches the match positions, or null if the lookup failed
     * @param error   the failure, or null if the lookup succeeded
     */
    private void showViewer(long ticket, Document doc, List<Match> matches, Throwable error) {
        // Another document was picked after this one, so this result is no longer wanted.
        // Without this check, a slow earlier pick could open its tab after the newer one.
        if (!latestChoice.isCurrent(ticket)) {
            return;
        }
        if (error != null) {
            status.setText("Could not open " + doc.title() + ": " + cause(error).getMessage());
            return;
        }
        DocumentViewerPanel viewer = new DocumentViewerPanel(
                new DocumentViewerController(doc, matches), viewerExecutor, exporter);
        opener.accept(query, viewer);
    }

    /**
     * @param outcome a finished search
     * @return the status line, such as "2 documents match "graph" (4 searched in 3 ms)"
     */
    private static String summary(SearchOutcome outcome) {
        int n = outcome.results().size();
        return n + (n == 1 ? " document matches" : " documents match")
                + " \"" + outcome.query() + "\" (" + outcome.documentsSearched()
                + " searched in " + outcome.elapsedMillis() + " ms)";
    }

    /**
     * Unwraps the {@link CompletionException} that the futures add, so the message is the real one.
     *
     * @param error the failure as the future reported it
     * @return the underlying cause, or {@code error} itself if there is none
     */
    private static Throwable cause(Throwable error) {
        return error instanceof CompletionException && error.getCause() != null
                ? error.getCause()
                : error;
    }

    /** @return how many documents the dropdown lists */
    int choiceCount() {
        return choices.getItemCount();
    }

    /**
     * @param index a dropdown position
     * @return the title of the document at that position
     */
    String choiceTitle(int index) {
        return choices.getItemAt(index).title();
    }

    /** @return the text the status line shows */
    String statusText() {
        return status.getText();
    }
}

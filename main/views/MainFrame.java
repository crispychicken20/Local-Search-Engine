package views;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import controllers.DocumentListController;
import controllers.DocumentStore;
import controllers.FileDocumentExporter;
import controllers.SearchEngine;
import models.Document;
import models.DocumentLibrary;

/**
 * The single main window: the document list on the left and the closable
 * search tabs on the right.
 *
 * <p>
 * The window wires the pieces together. Documents come from the saved
 * {@link DocumentStore} (case 1), the list and delete are handled by
 * {@link DocumentListController} (case 3), a search opens a
 * {@link SearchTabPanel} (case 2), and a document opens a reader or viewer
 * (cases 4 and 5). File work runs on the executor; Swing work returns to the
 * event thread.
 *
 * <p>
 * The frame shuts the executor down when the window closes, so no worker
 * thread outlives the window.
 */
public final class MainFrame extends JFrame {

    private final ExecutorService executor;
    private final SearchTabs searchTabs = new SearchTabs();
    private final SearchEngine engine;
    private final DocumentStore store = new DocumentStore(
            new File(System.getProperty("user.home"), ".local-search-engine.ser"));
    private final DocumentLibrary library = new DocumentLibrary();
    private final DocumentListPanel documentListPanel = new DocumentListPanel();
    private final DocumentListController documentListController;
    private final JMenuItem importItem = new JMenuItem("Import");
    private final JTextField searchField = new JTextField(20);

    /**
     * Builds the window. Call this on the event-dispatching thread.
     *
     * @param executor the executor for background work; the frame shuts it down on
     *                 close
     * @throws NullPointerException if {@code executor} is null
     */
    public MainFrame(ExecutorService executor) {
        super("Local Search Engine");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.engine = new SearchEngine(executor);
        this.documentListController = new DocumentListController(library, documentListPanel);

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                // Stop queued work too: the window is gone, so nobody will read its results.
                MainFrame.this.executor.shutdownNow();
            }
        });

        documentListPanel.onOpen(this::openDocumentTab);

        JPanel left = new JPanel(new BorderLayout(8, 8));
        left.add(buildSearchRow(), BorderLayout.NORTH);
        left.add(documentListPanel, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, searchTabs.view());
        split.setResizeWeight(0.3);
        setContentPane(split);

        JMenu fileMenu = new JMenu("File");
        fileMenu.add(importItem);
        importItem.addActionListener(event -> chooseDocument());
        JMenuBar menuBar = new JMenuBar();
        menuBar.add(fileMenu);
        setJMenuBar(menuBar);

        setSize(new Dimension(900, 600));
        setLocationRelativeTo(null);

        // Load the saved documents off the event thread, then show them.
        runDocumentTask("Loading documents", false, store::load);
    }

    /**
     * Opens a closable search tab on the right side.
     *
     * @param searchTerm the tab name
     * @param content    the component the tab shows
     */
    public void openSearchTab(String searchTerm, JComponent content) {
        searchTabs.openTab(searchTerm, content);
    }

    /**
     * Opens a reader tab for a document from the list. Runs on the event thread.
     *
     * @param document the document to show
     */
    public void openDocumentTab(Document document) {
        Objects.requireNonNull(document, "document");
        searchTabs.openTab(document.title(),
                new DocumentReaderPanel(document, executor, new FileDocumentExporter()));
    }

    private JPanel buildSearchRow() {
        JPanel row = new JPanel(new BorderLayout(4, 0));
        JButton search = new JButton("Search");
        row.add(searchField, BorderLayout.CENTER);
        row.add(search, BorderLayout.EAST);
        search.addActionListener(event -> runSearch());
        searchField.addActionListener(event -> runSearch());
        return row;
    }

    /** Opens a search tab for the typed query and runs the search over the listed documents. */
    private void runSearch() {
        String query = searchField.getText().strip();
        if (query.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Type a search term first.");
            return;
        }
        SearchTabPanel tab = new SearchTabPanel(query, library.documents(), engine,
                executor, new FileDocumentExporter(), this::openSearchTab);
        openSearchTab(query, tab);
        tab.runSearch();
    }

    private void chooseDocument() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION)
            return;

        File source = chooser.getSelectedFile();
        String input = JOptionPane.showInputDialog(this, "Document title", source.getName());
        if (input == null)
            return;

        String title = input.strip();
        if (title.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Enter a document title.");
            return;
        }

        // Ask before replacing a saved document with the same title
        boolean replace = store.containsTitle(title);
        if (replace) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Replace the saved document \"" + title + "\"?",
                    "Replace document", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION)
                return;
        }

        runDocumentTask("Importing " + title, true,
                () -> store.importFile(source, title, replace));
    }

    // Both loading and importing can throw an IOException
    private interface DocumentTask {
        void run() throws IOException;
    }

    /**
     * Runs a file task on the executor, then refreshes the list on the event thread.
     * Import is disabled while the task runs.
     */
    private void runDocumentTask(String message, boolean allowRetry, DocumentTask task) {
        importItem.setEnabled(false);
        setTitle("Local Search Engine - " + message + "...");

        executor.execute(() -> {
            try {
                task.run();
                // Not guarded by isDisplayable(): the load starts in the constructor, before
                // the window is shown, so the check would skip the first refresh.
                SwingUtilities.invokeLater(() -> {
                    refreshDocuments();
                    setTitle("Local Search Engine");
                    importItem.setEnabled(true);
                });
            } catch (IOException error) {
                SwingUtilities.invokeLater(() -> {
                    setTitle("Local Search Engine");
                    importItem.setEnabled(allowRetry);
                    JOptionPane.showMessageDialog(this, error.getMessage(),
                            "Document error", JOptionPane.ERROR_MESSAGE);
                });
            }
        });
    }

    /** Copies the stored documents into the list model, then refreshes the list. */
    private void refreshDocuments() {
        library.removeAll(library.documents());
        library.addAll(store.snapshot());
        documentListController.refresh();
    }
}

package views;

import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import models.Document;

import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import controllers.DocumentStore;

import controllers.FileDocumentExporter;
import models.Document;

/**
 * The single main window: the document list on the left and the closable
 * search tabs on the right.
 *
 * <p>
 * The frame does no long work itself. It holds the executor the entry point
 * created, so
 * panes added later can run their work on it, and it shuts that executor down
 * when the
 * window closes so no worker thread outlives the window.
 */
public final class MainFrame extends JFrame {

    private final ExecutorService executor;
    private final SearchTabs searchTabs = new SearchTabs();
    private final DocumentStore store = new DocumentStore(
            new File(System.getProperty("user.home"), ".local-search-engine.ser"));
    private final DefaultListModel<String> documentTitles = new DefaultListModel<>();
    private final JMenuItem importItem = new JMenuItem("Import");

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

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                // Stop queued work too: the window is gone, so nobody will read its results.
                MainFrame.this.executor.shutdownNow();
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                buildDocumentList(), searchTabs.view());
        split.setResizeWeight(0.3);
        setContentPane(split);

        setSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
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

    /** Opens a document tab on the EDT. */
    public void openDocumentTab(Document document) {
        Objects.requireNonNull(document, "document");
        searchTabs.openTab(document.title(),
                new DocumentReaderPanel(document, executor, new FileDocumentExporter()));
    }

    /**
     * Builds the left pane. Cases 1 and 3 fill in the list; the progress bar is
     * shown while
     * a document imports (case 1), so the import does not block the window.
     *
     * @return the left pane
     */
    private JComponent buildDocumentList() {
        JPanel left = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0;
        gbc.gridy = 0;

        left.add(new JLabel("Documents"), gbc);

        JProgressBar importProgress = new JProgressBar(0, 100);
        importProgress.setStringPainted(true);
        importProgress.setVisible(false);
        gbc.gridy = 1;
        left.add(importProgress, gbc);

        // Reuse the progress bar already in the left panel
        importProgress.setIndeterminate(true);

        // Put the document list below the progress bar
        gbc.gridy = 2;
        gbc.weightx = 1;
        gbc.weighty = 1;
        gbc.fill = GridBagConstraints.BOTH;
        left.add(new JScrollPane(new JList<>(documentTitles)), gbc);

        // Add File to Import
        JMenu fileMenu = new JMenu("File");
        fileMenu.add(importItem);
        importItem.addActionListener(event -> chooseDocument(importProgress));

        JMenuBar menuBar = new JMenuBar();
        menuBar.add(fileMenu);
        setJMenuBar(menuBar);

        // Load previously imported documents when the app opens.
        runDocumentTask(importProgress, "Loading documents...", false, store::load);
        return left;
    }

    private void chooseDocument(JProgressBar progress) {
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
            int answer = JOptionPane.showConfirmDialog(this, "Replace the saved document \"" + title + "\"?",
                    "Replace document", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION)
                return;
        }

        runDocumentTask(progress, "Importing " + title + "...", true,
                () -> store.importFile(source, title, replace));
    }

    // Both loading and importing can throw an ioexception
    private interface DocumentTask {
        void run() throws IOException;
    }

    private void runDocumentTask(JProgressBar progress, String message, boolean allowRetry, DocumentTask task) {
        importItem.setEnabled(false);
        progress.setString(message);
        progress.setVisible(true);

        // Run file work on the existing worker so the window stays responsive
        executor.execute(() -> {
            try {
                task.run();
                SwingUtilities.invokeLater(() -> {
                    if (isDisplayable()) {
                        refreshDocumentTitles();
                        progress.setVisible(false);
                        importItem.setEnabled(true);
                    }
                });
            } catch (IOException error) {
                SwingUtilities.invokeLater(() -> {
                    if (isDisplayable()) {
                        progress.setVisible(false);
                        importItem.setEnabled(allowRetry);
                        JOptionPane.showMessageDialog(this, error.getMessage(),
                                "Document error", JOptionPane.ERROR_MESSAGE);
                    }
                });
            }
        });
    }

    private void refreshDocumentTitles() {
        ArrayList<String> titles = new ArrayList<>();
        for (Document document : store.snapshot()) {
            titles.add(document.title());
        }
        titles.sort(String.CASE_INSENSITIVE_ORDER);
        documentTitles.clear();
        for (String title : titles) {
            documentTitles.addElement(title);
        }
    }
}

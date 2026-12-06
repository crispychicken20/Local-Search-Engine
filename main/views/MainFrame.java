package views;

import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Objects;
import java.util.concurrent.ExecutorService;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JSplitPane;

import controllers.FileDocumentExporter;
import controllers.DocumentListController; 
import models.Document;
import models.DocumentLibrary; 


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
	
	private final DocumentLibrary documentLibrary = new DocumentLibrary(); 
	private final DocumentListPanel documentListPanel = new DocumentListPanel(); 
	private final DocumentListController documentListController; 

    private final ExecutorService executor;
    private final SearchTabs searchTabs = new SearchTabs();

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

        documentListController = new DocumentListController(documentLibrary, documentListPanel); 
        
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                // Stop queued work too: the window is gone, so nobody will read its results.
                MainFrame.this.executor.shutdownNow();
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, 
                documentListPanel, searchTabs.view());
        
        split.setResizeWeight(0.3);
        setContentPane(split);

        setSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
    }
    
    public void addDocument(Document document) {
    	documentLibrary.add(document);
    	documentListController.refresh(); 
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
        return left;
    }
}

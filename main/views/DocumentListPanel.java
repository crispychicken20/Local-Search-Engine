package views;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;

import models.Document;

/**
 * The panel class used for the document display on the left side. 
 */

public final class DocumentListPanel extends JPanel implements DocumentListView {

    private final DocumentTableModel tableModel = new DocumentTableModel();
    private final JTable table = new JTable(tableModel);
    private final JButton deleteButton = new JButton("Delete selected");

    private Runnable deleteAction = () -> {
    };

    /**
     * constructor for the document list panel. Builds a new panel with 3 columns
     * and the proper buttons for the UI. 
     */
    public DocumentListPanel() {
        super(new BorderLayout(8, 8));

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(1).setPreferredWidth(350);
        table.getColumnModel().getColumn(2).setPreferredWidth(70);

        add(new JLabel("Documents"), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        controls.add(deleteButton);
        add(controls, BorderLayout.SOUTH);

        deleteButton.addActionListener(event -> deleteAction.run());
    }

    /**
     * In order of what appears: Set documents - from interface. 
     * checkedDocuments - from interface
     * clearChecks - handles clearing out the check marks from the table
     * onDelete - from interface
     * showDeleteConfirmation - from interface
     * 
     */
    @Override
    public void setDocuments(List<Document> documents) {
        tableModel.setDocuments(Objects.requireNonNull(documents));
    }

    @Override
    public List<Document> checkedDocuments() {
        return tableModel.checkedDocuments();
    }

   
    public void clearChecks() {
        tableModel.clearChecks(); 
    }

    @Override
    public void onDelete(Runnable action) {
        deleteAction = Objects.requireNonNull(action);
    }

    /**
     * Runs {@code action} with a document when its row is double-clicked. This is not part
     * of {@link DocumentListView}, so the list controller and its tests do not need it.
     *
     * @param action receives the double-clicked document
     */
    public void onOpen(Consumer<Document> action) {
        Objects.requireNonNull(action);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() != 2) {
                    return;
                }
                int row = table.rowAtPoint(event.getPoint());
                if (row >= 0) {
                    action.accept(tableModel.documentAt(row));
                }
            }
        });
    }

    @Override
    public void showDeleteConfirmation(List<Document> documents,
                                       Runnable confirmedAction) {
        if (documents.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this,
                    "Select at least one document.",
                    "Nothing selected",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.add(new JLabel("Delete the following documents?"),
                BorderLayout.NORTH);

        String[] titles = documents.stream()
                .map(Document::title)
                .toArray(String[]::new);

        javax.swing.JList<String> titleList =
                new javax.swing.JList<>(titles);

        JScrollPane scrollPane = new JScrollPane(titleList);
        scrollPane.setPreferredSize(new Dimension(350, 180));
        content.add(scrollPane, BorderLayout.CENTER);

        int result = JOptionPane.showConfirmDialog(
                this,
                content,
                "Confirm deletion",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

        if (result == JOptionPane.YES_OPTION) {
            confirmedAction.run();
        }
    }
}
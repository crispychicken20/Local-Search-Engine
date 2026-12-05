package views;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import controllers.DocumentExporter;
import models.Document;

/** Read-only document view with download. */
public final class DocumentReaderPanel extends JPanel {

    private final Document document;
    private final Executor executor;
    private final DocumentExporter exporter;
    private final JButton download = new JButton("Download");
    private final JLabel status = new JLabel(" ");

    public DocumentReaderPanel(Document document, Executor executor, DocumentExporter exporter) {
        super(new BorderLayout());
        this.document = Objects.requireNonNull(document, "document");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.exporter = Objects.requireNonNull(exporter, "exporter");

        JTextArea text = new JTextArea(document.text());
        text.setEditable(false);
        text.setCaretPosition(0);
        add(new JScrollPane(text), BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(download);
        controls.add(status);
        add(controls, BorderLayout.SOUTH);
        download.addActionListener(event -> chooseDestination());
    }

    private void chooseDestination() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Download " + document.title());
        String name = document.title().replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (name.isEmpty()) {
            name = "document";
        }
        if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".txt")) {
            name += ".txt";
        }
        chooser.setSelectedFile(new File(name));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        beginDownload(chooser.getSelectedFile().toPath());
    }

    void beginDownload(Path destination) {
        download.setEnabled(false);
        status.setText("Checking destination...");
        try {
            CompletableFuture.supplyAsync(() -> Files.exists(destination), executor)
                    .whenComplete((exists, error) -> SwingUtilities.invokeLater(() -> {
                        if (error != null) {
                            download.setEnabled(true);
                            showError(error);
                        } else if (exists) {
                            int decision = JOptionPane.showConfirmDialog(this,
                                    "Replace the existing file?\n" + destination,
                                    "Confirm download", JOptionPane.YES_NO_OPTION,
                                    JOptionPane.WARNING_MESSAGE);
                            if (decision == JOptionPane.YES_OPTION) {
                                downloadTo(destination);
                            } else {
                                download.setEnabled(true);
                                status.setText(" ");
                            }
                        } else {
                            downloadTo(destination);
                        }
                    }));
        } catch (RejectedExecutionException error) {
            download.setEnabled(true);
            showError(error);
        }
    }

    private void downloadTo(Path destination) {
        download.setEnabled(false);
        status.setText("Saving...");
        try {
            CompletableFuture.runAsync(() -> {
                try {
                    exporter.export(document, destination);
                } catch (IOException e) {
                    throw new CompletionException(e);
                }
            }, executor).whenComplete((unused, error) -> SwingUtilities.invokeLater(() -> {
                download.setEnabled(true);
                if (error == null) {
                    status.setText("Saved to " + destination);
                } else {
                    Throwable cause = error instanceof CompletionException ? error.getCause() : error;
                    showError(cause);
                }
            }));
        } catch (RejectedExecutionException e) {
            download.setEnabled(true);
            showError(e);
        }
    }

    private void showError(Throwable error) {
        status.setText("Download failed");
        String message = error.getMessage() == null ? error.toString() : error.getMessage();
        JOptionPane.showMessageDialog(this, "Could not download document:\n" + message,
                "Download failed", JOptionPane.ERROR_MESSAGE);
    }
}

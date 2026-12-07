package views;

import java.awt.BorderLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

import javax.swing.JPanel;

import controllers.DocumentExporter;
import controllers.DocumentViewerController;
import models.Document;

/** Compatibility panel that uses the shared document viewer. */
public final class DocumentReaderPanel extends JPanel {
    private final DocumentViewerPanel viewer;

    public DocumentReaderPanel(Document document, Executor executor, DocumentExporter exporter) {
        super(new BorderLayout());
        viewer = new DocumentViewerPanel(
                new DocumentViewerController(document, List.of()), executor, exporter);
        add(viewer, BorderLayout.CENTER);
    }

    void beginDownload(Path destination) {
        viewer.beginDownload(destination);
    }
}

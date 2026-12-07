package views;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;

import controllers.DocumentExporter;
import controllers.DocumentViewerController;
import models.Match;

/**
 * The document viewer tab (use cases 4 and 5): the full text with every match highlighted,
 * Previous and Next buttons, a status line, and a Download button.
 *
 * <p>
 * The panel searches nothing. Its matches come from the controller, which was given them by
 * the search. Only this class touches Swing; the controller and the navigator can be tested
 * without a display.
 *
 * <p>
 * Every method here runs on the event thread. The file check and the save run on the executor,
 * and their results return through {@code SwingUtilities.invokeLater}. The save itself is the
 * team's {@link DocumentExporter} (use case 5).
 */
public final class DocumentViewerPanel extends JPanel {

    private static final int TEXT_CHUNK = 32 * 1024;
    private static final int HIGHLIGHT_CHUNK = 200;

    /** Yellow for every match. */
    private static final Highlighter.HighlightPainter MATCH_PAINTER =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 235, 120));

    /** Orange for the current match. It is drawn over the yellow one below it. */
    private static final Highlighter.HighlightPainter CURRENT_PAINTER =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 150, 40));

    private final DocumentViewerController controller;
    private final Executor executor;
    private final DocumentExporter exporter;
    private final JTextArea textArea = new JTextArea();
    private final JButton previous = new JButton("Previous");
    private final JButton next = new JButton("Next");
    private final JButton download = new JButton("Download");
    private final JLabel status = new JLabel();

    // The tag of the one highlight that marks the current match; null when there is none.
    private Object currentTag;
    private int loadedChars;
    private int highlightedMatches;
    private boolean ready;

    /**
     * Builds the viewer for one document and its matches. Call this on the event thread.
     *
     * @param controller the document and its matches; must not be null
     * @param executor   runs the file check and the save; must not be null
     * @param exporter   writes the document when Download is pressed; must not be null
     * @throws NullPointerException if an argument is null
     */
    public DocumentViewerPanel(DocumentViewerController controller, Executor executor,
                               DocumentExporter exporter) {
        this.controller = Objects.requireNonNull(controller, "controller");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.exporter = Objects.requireNonNull(exporter, "exporter");
        setLayout(new BorderLayout());

        boolean largeDocument = controller.document().length() > TEXT_CHUNK;
        if (!largeDocument) {
            textArea.setText(controller.document().text());
            loadedChars = controller.document().length();
        }
        textArea.setEditable(false);
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);
        previous.addActionListener(e -> onPrevious());
        next.addActionListener(e -> onNext());
        download.addActionListener(e -> onDownload());

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(previous);
        controls.add(next);
        controls.add(status);
        controls.add(download);

        boolean hasMatches = !controller.matches().isEmpty();
        previous.setVisible(hasMatches);
        next.setVisible(hasMatches);
        status.setVisible(hasMatches || largeDocument);

        add(new JScrollPane(textArea), BorderLayout.CENTER);
        add(controls, BorderLayout.SOUTH);
        if (largeDocument) {
            status.setText("Loading document...");
            previous.setEnabled(false);
            next.setEnabled(false);
            SwingUtilities.invokeLater(this::loadMoreText);
        } else {
            addMoreHighlights();
        }
    }

    private void loadMoreText() {
        String content = controller.document().text();
        int end = Math.min(content.length(), loadedChars + TEXT_CHUNK);
        textArea.append(content.substring(loadedChars, end));
        loadedChars = end;
        if (loadedChars < content.length()) {
            SwingUtilities.invokeLater(this::loadMoreText);
        } else {
            addMoreHighlights();
        }
    }

    private void addMoreHighlights() {
        var matches = controller.matches();
        int end = Math.min(matches.size(), highlightedMatches + HIGHLIGHT_CHUNK);
        while (highlightedMatches < end) {
            addHighlight(matches.get(highlightedMatches++), MATCH_PAINTER);
        }
        if (highlightedMatches < matches.size()) {
            SwingUtilities.invokeLater(this::addMoreHighlights);
        } else {
            ready = true;
            status.setVisible(!matches.isEmpty());
            showCurrent();
        }
    }

    /** Moves to the next match and shows it. Called by the Next button. */
    public void onNext() {
        if (!ready) return;
        controller.next();
        showCurrent();
    }

    /** Moves to the previous match and shows it. Called by the Previous button. */
    public void onPrevious() {
        if (!ready) return;
        controller.previous();
        showCurrent();
    }

    /**
     * Asks where to save, then saves the document there. Called by the Download button.
     *
     * <p>
     * The file dialog is modal and is allowed by the Nov 9 change. The existence check and the
     * save run on the executor, so the window keeps responding while a large file is written.
     */
    public void onDownload() {
        JFileChooser chooser = new JFileChooser();
        String name = controller.document().title().replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (name.isEmpty()) name = "document";
        if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".txt")) name += ".txt";
        chooser.setSelectedFile(new File(name));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        beginDownload(chooser.getSelectedFile().toPath());
    }

    void beginDownload(Path target) {
        download.setEnabled(false);
        // The check is a quick file lookup, but it still runs on the executor, as the team's
        // reader does, so the event thread never waits on the disk.
        CompletableFuture.supplyAsync(() -> Files.exists(target), executor)
                .whenComplete((exists, error) ->
                        SwingUtilities.invokeLater(() -> afterExistsCheck(target, exists, error)));
    }

    /**
     * Asks before replacing an existing file, then starts the save. Runs on the event thread.
     *
     * @param target the chosen file
     * @param exists whether the file already exists, or null if the check failed
     * @param error  the failure of the check, or null if the check succeeded
     */
    private void afterExistsCheck(Path target, Boolean exists, Throwable error) {
        if (error != null) {
            showSaveResult(null, error);
            return;
        }
        // The exporter replaces an existing file without asking, so ask here first.
        if (exists && JOptionPane.showConfirmDialog(this,
                "Replace the existing file?\n" + target, "Confirm download",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            download.setEnabled(true);
            return;
        }
        startSave(target).whenComplete(
                (path, saveError) -> SwingUtilities.invokeLater(() -> showSaveResult(path, saveError)));
    }

    /**
     * Writes the document to {@code target} on the executor, using the team's exporter.
     * Package-private so the tests can run a save without opening a file dialog.
     *
     * @param target the file to create or replace
     * @return a future that completes with {@code target} once the file is written, or fails with
     *         an {@link UncheckedIOException} that holds the {@link IOException}
     */
    CompletableFuture<Path> startSave(Path target) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                exporter.export(controller.document(), target);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return target;
        }, executor);
    }

    /**
     * Shows the outcome of a save in a message dialog. Runs on the event thread.
     *
     * @param path  the saved file, or null if the save failed
     * @param error the failure, or null if the save succeeded
     */
    private void showSaveResult(Path path, Throwable error) {
        download.setEnabled(true);
        if (error == null) {
            JOptionPane.showMessageDialog(this, "Saved to " + path);
            return;
        }
        // The futures wrap failures, so unwrap to the real cause for the message.
        Throwable cause = error;
        if (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof UncheckedIOException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage() == null ? cause.toString() : cause.getMessage();
        JOptionPane.showMessageDialog(this, "Could not save: " + message,
                "Save failed", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Puts the current-match highlight, the status text and the scroll position in line with
     * the controller. Runs on the event thread.
     */
    private void showCurrent() {
        Highlighter highlighter = textArea.getHighlighter();
        // Remove the old current highlight before adding the new one, on the same thread,
        // so a repaint never shows two current matches.
        if (currentTag != null) {
            highlighter.removeHighlight(currentTag);
            currentTag = null;
        }

        Optional<Match> current = controller.current();
        if (current.isPresent()) {
            // Added last, so it paints on top of the yellow highlight under it.
            currentTag = addHighlight(current.get(), CURRENT_PAINTER);
            scrollToMatch(current.get());
        }
        status.setText(controller.statusText());
        previous.setEnabled(current.isPresent());
        next.setEnabled(current.isPresent());
    }

    /**
     * Scrolls the text so the match is visible.
     *
     * @param m the match to show
     */
    private void scrollToMatch(Match m) {
        try {
            Rectangle2D where = textArea.modelToView2D(m.start());
            // Null until the text is laid out, for example before the window is shown.
            // There is nothing to scroll to in that state, so skip the scroll.
            if (where != null) {
                textArea.scrollRectToVisible(where.getBounds());
            }
        } catch (BadLocationException e) {
            // The controller already checked that every match lies inside the text, so this
            // means a bug. Rethrow with the cause instead of hiding it.
            throw new IllegalStateException("match " + m + " is outside the text", e);
        }
    }

    /**
     * Adds a highlight over a match.
     *
     * @param m       the match to highlight
     * @param painter the colour to paint it with
     * @return the tag that removes this highlight
     */
    private Object addHighlight(Match m, Highlighter.HighlightPainter painter) {
        try {
            return textArea.getHighlighter().addHighlight(m.start(), m.end(), painter);
        } catch (BadLocationException e) {
            throw new IllegalStateException("match " + m + " is outside the text", e);
        }
    }

    /** @return how many matches carry the ordinary (yellow) highlight */
    int matchHighlightCount() {
        return (int) Arrays.stream(textArea.getHighlighter().getHighlights())
                .filter(h -> h.getPainter() == MATCH_PAINTER)
                .count();
    }

    /** @return the start of the current match's highlight, or -1 if there is none */
    int currentHighlightStart() {
        return Arrays.stream(textArea.getHighlighter().getHighlights())
                .filter(h -> h.getPainter() == CURRENT_PAINTER)
                .mapToInt(Highlighter.Highlight::getStartOffset)
                .findFirst()
                .orElse(-1);
    }

    /** @return the text the status line shows */
    String statusText() {
        return status.getText();
    }

    /** @return true if Previous and Next are enabled */
    boolean navigationEnabled() {
        return previous.isEnabled() && next.isEnabled();
    }

    boolean contentReady() {
        return ready;
    }
}

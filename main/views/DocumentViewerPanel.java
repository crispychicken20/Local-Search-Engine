package views;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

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

import controllers.DocumentDownloader;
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
 * Every method here runs on the event thread. The save runs on the executor inside
 * {@link DocumentDownloader}, and its result returns through {@code SwingUtilities.invokeLater}.
 */
public final class DocumentViewerPanel extends JPanel {

    /** Yellow for every match. */
    private static final Highlighter.HighlightPainter MATCH_PAINTER =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 235, 120));

    /** Orange for the current match. It is drawn over the yellow one below it. */
    private static final Highlighter.HighlightPainter CURRENT_PAINTER =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 150, 40));

    private final DocumentViewerController controller;
    private final DocumentDownloader downloader;
    private final JTextArea textArea = new JTextArea();
    private final JButton previous = new JButton("Previous");
    private final JButton next = new JButton("Next");
    private final JLabel status = new JLabel();

    // The tag of the one highlight that marks the current match; null when there is none.
    private Object currentTag;

    /**
     * Builds the viewer for one document and its matches. Call this on the event thread.
     *
     * @param controller the document and its matches; must not be null
     * @param downloader writes the document when Download is pressed; must not be null
     * @throws NullPointerException if an argument is null
     */
    public DocumentViewerPanel(DocumentViewerController controller, DocumentDownloader downloader) {
        this.controller = Objects.requireNonNull(controller, "controller");
        this.downloader = Objects.requireNonNull(downloader, "downloader");
        setLayout(new BorderLayout());

        textArea.setText(controller.document().text());
        textArea.setEditable(false);
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);
        // Every match is highlighted once, here. Moving between matches only swaps the
        // current highlight, so Next and Previous stay fast on a long document.
        for (Match m : controller.matches()) {
            addHighlight(m, MATCH_PAINTER);
        }

        previous.addActionListener(e -> onPrevious());
        next.addActionListener(e -> onNext());
        JButton download = new JButton("Download");
        download.addActionListener(e -> onDownload());

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(previous);
        controls.add(next);
        controls.add(status);
        controls.add(download);

        add(new JScrollPane(textArea), BorderLayout.CENTER);
        add(controls, BorderLayout.SOUTH);
        showCurrent();
    }

    /** Moves to the next match and shows it. Called by the Next button. */
    public void onNext() {
        controller.next();
        showCurrent();
    }

    /** Moves to the previous match and shows it. Called by the Previous button. */
    public void onPrevious() {
        controller.previous();
        showCurrent();
    }

    /**
     * Asks where to save, then writes the document there. Called by the Download button.
     *
     * <p>
     * The file dialog is modal and is allowed by the Nov 9 change. The write itself runs on
     * the executor, so the window keeps responding while a large file is written.
     */
    public void onDownload() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(controller.document().title() + ".txt"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        startSave(chooser.getSelectedFile().toPath()).whenComplete(
                (path, error) -> SwingUtilities.invokeLater(() -> showSaveResult(path, error)));
    }

    /**
     * Starts writing the document to {@code target} on the executor. Package-private so the
     * tests can run a save without opening a file dialog.
     *
     * @param target the file to create or overwrite
     * @return a future that completes with {@code target} once the file is written
     */
    CompletableFuture<Path> startSave(Path target) {
        return downloader.downloadAsync(controller.document(), target);
    }

    /**
     * Shows the outcome of a save in a message dialog. Runs on the event thread.
     *
     * @param path  the saved file, or null if the save failed
     * @param error the failure, or null if the save succeeded
     */
    private void showSaveResult(Path path, Throwable error) {
        if (error == null) {
            JOptionPane.showMessageDialog(this, "Saved to " + path);
            return;
        }
        // The executor wraps a failure in CompletionException. Show the real cause.
        Throwable cause = error instanceof CompletionException && error.getCause() != null
                ? error.getCause()
                : error;
        JOptionPane.showMessageDialog(this, "Could not save: " + cause.getMessage(),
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
}

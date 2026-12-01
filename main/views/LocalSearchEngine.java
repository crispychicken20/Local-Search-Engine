package views;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.swing.SwingUtilities;

/**
 * Entry point for the Local Search Engine application.
 *
 * <p>The window is built on the event-dispatching thread, as Swing requires. The executor is
 * created here and handed to the frame, which owns its shutdown.
 */
public final class LocalSearchEngine {

    private LocalSearchEngine() {
    }

    /**
     * Starts the application.
     *
     * @param args unused
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            // Two workers: one can import while the other searches, so a slow search cannot
            // stop an import from starting.
            ExecutorService executor = Executors.newFixedThreadPool(2);
            new MainFrame(executor).setVisible(true);
        });
    }
}

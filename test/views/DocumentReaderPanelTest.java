package views;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import models.Document;

class DocumentReaderPanelTest {

    @TempDir
    Path directory;

    @Test
    @Timeout(15)
    void largeDownloadKeepsEventThreadResponsive() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService workers = Executors.newSingleThreadExecutor();
        try {
            Document document = new Document("large", "a".repeat(3 * 1024 * 1024));
            AtomicReference<DocumentReaderPanel> panel = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> panel.set(new DocumentReaderPanel(
                    document, workers, (ignored, path) -> {
                        started.countDown();
                        try {
                            release.await();
                        } catch (InterruptedException error) {
                            Thread.currentThread().interrupt();
                            throw new IOException("Interrupted", error);
                        }
                    })));

            SwingUtilities.invokeAndWait(() -> panel.get().beginDownload(directory.resolve("new.txt")));
            assertTrue(started.await(5, TimeUnit.SECONDS));

            long start = System.nanoTime();
            SwingUtilities.invokeAndWait(() -> { });
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertTrue(elapsedMillis < 500, "event thread took " + elapsedMillis + " ms");
        } finally {
            release.countDown();
            workers.shutdownNow();
        }
    }
}

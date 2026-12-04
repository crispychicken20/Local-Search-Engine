package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import models.Document;

class DocumentDownloaderTest {

    @TempDir
    Path dir;

    /** Every byte value 0 to 255 exactly once, so any lossy mapping shows up in the test. */
    private static byte[] allByteValues() {
        byte[] bytes = new byte[256];
        for (int i = 0; i < 256; i++) {
            bytes[i] = (byte) i;
        }
        return bytes;
    }

    @Test
    void writeExactReproducesEveryByteValue() throws Exception {
        // 1. Import the bytes the way case 1 does: decode them as ISO-8859-1.
        byte[] original = allByteValues();
        Document doc = new Document("All bytes",
                new String(original, StandardCharsets.ISO_8859_1));

        // 2. Write the document back out.
        Path out = dir.resolve("copy.bin");
        DocumentDownloader.writeExact(doc, out);

        // 3. The copy must match the original byte for byte, including bytes above 127.
        assertArrayEquals(original, Files.readAllBytes(out));
    }

    @Test
    void downloadAsyncWritesFileAndCompletesWithTarget() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            byte[] original = allByteValues();
            Document doc = new Document("All bytes",
                    new String(original, StandardCharsets.ISO_8859_1));
            Path out = dir.resolve("async.bin");

            Path result = new DocumentDownloader(pool).downloadAsync(doc, out).get();

            assertEquals(out, result);
            assertArrayEquals(original, Files.readAllBytes(out));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void writeRejectsCharsThatCannotRoundTrip() {
        // The euro sign is U+20AC, above 255, so it has no single-byte ISO-8859-1 form.
        Document doc = new Document("Price", "cost: €5");
        Path out = dir.resolve("never.txt");

        assertThrows(IllegalStateException.class,
                () -> DocumentDownloader.writeExact(doc, out));

        // Nothing is written, so the caller never gets a silently corrupted copy.
        assertFalse(Files.exists(out));
    }

    @Test
    void failedWriteCompletesExceptionallyWithTheIoCause() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            // The parent folder does not exist, so the write must fail.
            Path missing = dir.resolve("no-such-folder").resolve("out.txt");
            DocumentDownloader downloader = new DocumentDownloader(pool);

            ExecutionException e = assertThrows(ExecutionException.class,
                    () -> downloader.downloadAsync(new Document("x", "abc"), missing).get());

            // The future wraps the failure, and the original IOException stays as the cause.
            assertInstanceOf(UncheckedIOException.class, e.getCause());
            assertNotNull(e.getCause().getCause());
        } finally {
            pool.shutdownNow();
        }
    }
}

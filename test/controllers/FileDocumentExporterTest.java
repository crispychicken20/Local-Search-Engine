package controllers;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import models.Document;

class FileDocumentExporterTest {

    @TempDir
    Path directory;

    private final FileDocumentExporter exporter = new FileDocumentExporter();

    @Test
    void writesTheOriginalTextExactly() throws IOException {
        Document document = new Document("notes", "First LINE\r\nSecond line\n");
        Path target = directory.resolve("download.txt");

        exporter.export(document, target);

        assertArrayEquals(document.text().getBytes(StandardCharsets.US_ASCII),
                Files.readAllBytes(target));
        assertEquals("First LINE\r\nSecond line\n", document.text());
    }

    @Test
    void replacesExistingFileAfterPreparingCompleteCopy() throws IOException {
        Path target = directory.resolve("download.txt");
        Files.writeString(target, "old content", StandardCharsets.US_ASCII);

        exporter.export(new Document("notes", "new content"), target);

        assertEquals("new content", Files.readString(target, StandardCharsets.US_ASCII));
    }

    @Test
    void invalidAsciiDoesNotDamageAnExistingFile() throws IOException {
        Path target = directory.resolve("download.txt");
        Files.writeString(target, "old content", StandardCharsets.US_ASCII);

        IOException error = assertThrows(IOException.class,
                () -> exporter.export(new Document("notes", "caf\u00e9"), target));

        assertEquals("Document contains characters outside ASCII", error.getMessage());
        assertEquals("old content", Files.readString(target, StandardCharsets.US_ASCII));
    }

    @Test
    void missingDestinationDirectoryReportsFailure() {
        Path target = directory.resolve("missing").resolve("download.txt");

        assertThrows(IOException.class,
                () -> exporter.export(new Document("notes", "data"), target));
    }

    @Test
    void exportsEmptyDocument() throws IOException {
        Path target = directory.resolve("empty.txt");

        exporter.export(new Document("empty", ""), target);

        assertEquals(0, Files.size(target));
    }

    @Test
    void exportsSeveralMegabytes() throws IOException {
        String content = "Line one\r\n".repeat(300_000);
        Path target = directory.resolve("large.txt");

        exporter.export(new Document("large", content), target);

        assertArrayEquals(content.getBytes(StandardCharsets.US_ASCII),
                Files.readAllBytes(target));
    }
}

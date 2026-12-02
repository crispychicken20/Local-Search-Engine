package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import models.Document;

class DocumentStoreTest {

    @TempDir // junit gives each test its own folder and cleans it up afterward
    Path folder;

    @Test
    void keepsOriginalCopyAfterSourceChanges() throws IOException {
        String original = "First line\r\nSecond line\n";
        Path source = Files.writeString(folder.resolve("notes.txt"), original);
        Path saved = folder.resolve("documents.ser");
        DocumentStore store = new DocumentStore(saved.toFile());
        store.importFile(source.toFile(), "My Notes", false);
        Files.writeString(source, "Changed text");
        DocumentStore reopened = new DocumentStore(saved.toFile());
        reopened.load();
        List<Document> documents = reopened.snapshot();

        assertEquals(1, documents.size());
        assertEquals("My Notes", documents.get(0).title());
        assertEquals(original, documents.get(0).text());
    }

    @Test
    void reuploadKeepsOneDocumentPerTitle() throws IOException {
        Path source = Files.writeString(folder.resolve("notes.txt"), "Original text");
        DocumentStore store = new DocumentStore(folder.resolve("documents.ser").toFile());
        store.importFile(source.toFile(), "Notes", false);
        Files.writeString(source, "Updated text");
        store.importFile(source.toFile(), "Notes", true);
        List<Document> documents = store.snapshot();

        assertEquals(1, documents.size());
        assertEquals("Notes", documents.get(0).title());
        assertEquals("Updated text", documents.get(0).text());
    }

    @Test
    void importsSeveralMegabytes() throws IOException {
        String text = "a".repeat(3 * 1024 * 1024); // this creates a 3 MB ASCII file to check that large imports work
        Path source = Files.writeString(folder.resolve("large.txt"), text);
        DocumentStore store = new DocumentStore(folder.resolve("documents.ser").toFile());
        store.importFile(source.toFile(), "Large File", false);
        Document document = store.snapshot().get(0);

        assertEquals(text, document.text());
    }

    @Test
    void rejectsNonAsciiText() throws IOException {
        Path source = Files.writeString(folder.resolve("notes.txt"), "café");
        DocumentStore store = new DocumentStore(folder.resolve("documents.ser").toFile());

        assertThrows(IOException.class, () -> store.importFile(source.toFile(), "Notes", false));
        assertTrue(store.snapshot().isEmpty());
    }
}
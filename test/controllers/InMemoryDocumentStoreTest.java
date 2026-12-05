package controllers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import models.Document;

class InMemoryDocumentStoreTest {

    @Test
    void findReturnsTheDocumentPutUnderThatTitle() {
        InMemoryDocumentStore store = new InMemoryDocumentStore();
        Document graphs = new Document("Graphs", "graph text");
        store.put(graphs);

        assertSame(graphs, store.find("Graphs").orElseThrow());
    }

    @Test
    void findReturnsEmptyForUnknownTitle() {
        InMemoryDocumentStore store = new InMemoryDocumentStore();
        store.put(new Document("Graphs", "graph text"));

        assertTrue(store.find("Cooking").isEmpty());
    }

    @Test
    void findIsCaseSensitive() {
        // Titles are the keys, so "graphs" and "Graphs" name different documents.
        InMemoryDocumentStore store = new InMemoryDocumentStore();
        store.put(new Document("Graphs", "graph text"));

        assertTrue(store.find("graphs").isEmpty());
    }

    @Test
    void putWithSameTitleReplacesTheOldDocument() {
        // 1. Store an original copy.
        InMemoryDocumentStore store = new InMemoryDocumentStore();
        store.put(new Document("Notes", "first version"));

        // 2. Re-import under the same title with new text.
        Document newer = new Document("Notes", "second version");
        store.put(newer);

        // 3. The newest copy wins and the list still has only one entry.
        assertSame(newer, store.find("Notes").orElseThrow());
        assertEquals(1, store.allSortedByTitle().size());
    }

    @Test
    void allSortedByTitleIsCaseInsensitive() {
        InMemoryDocumentStore store = new InMemoryDocumentStore();
        store.put(new Document("cooking", "c"));
        store.put(new Document("Graphs", "g"));
        store.put(new Document("alpha", "a"));

        List<String> titles = store.allSortedByTitle().stream().map(Document::title).toList();
        assertEquals(List.of("alpha", "cooking", "Graphs"), titles);
    }

    @Test
    void emptyStoreGivesEmptyList() {
        assertTrue(new InMemoryDocumentStore().allSortedByTitle().isEmpty());
    }

    @Test
    void snapshotDoesNotChangeWhenLaterDocumentsArrive() {
        InMemoryDocumentStore store = new InMemoryDocumentStore();
        store.put(new Document("A", "a"));
        List<Document> before = store.allSortedByTitle();

        store.put(new Document("B", "b"));

        assertEquals(1, before.size());
        assertEquals(2, store.allSortedByTitle().size());
    }

    @Test
    void putRejectsNull() {
        assertThrows(NullPointerException.class,
                () -> new InMemoryDocumentStore().put(null));
    }

    @Test
    void findRejectsNullTitle() {
        assertThrows(NullPointerException.class,
                () -> new InMemoryDocumentStore().find(null));
    }
}

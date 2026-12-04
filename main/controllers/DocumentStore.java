package controllers;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import models.Document;

// Imports documents and keeps a saved copy for the next time the app opens
public final class DocumentStore {
    private final File saveFile;
    // Each title maps to one document and volatile lets other threads see the new map when we replace it
    private volatile Map<String, Document> documents = Map.of();

    public DocumentStore(File saveFile) {

        // this keeps the full path so we can find the folder where the file belongs
        this.saveFile = saveFile.getAbsoluteFile();
    }

    public boolean containsTitle(String title) {
        return documents.containsKey(title);
    }

    public List<Document> snapshot() {
        return List.copyOf(documents.values());  // give search a copy of the current document list
    }

    // Synchronized keeps loading and importing from changing the collection at the same time
    public synchronized void load() throws IOException {
        if (!saveFile.exists()) return;

        Map<String, Document> loaded = new HashMap<>(); // Builds a temporary map so we only replace the current map after everything loads

        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(saveFile))) {
            int count = in.readInt();
            if (count < 0) {
                throw new IOException("The saved document list is invalid.");
            }
            for (int i = 0; i < count; i++) {
                String title = in.readUTF(); // Reads the title, text length, and text in the order that they were saved
                int length = in.readInt();

                if (length < 0) throw new IOException("Invalid saved document: " + title);

                byte[] bytes = in.readNBytes(length);

                if (bytes.length != length) throw new IOException("Incomplete saved document: " + title);

                String text = new String(bytes, StandardCharsets.US_ASCII);
                loaded.put(title, new Document(title, text));
            }
        }

        documents = loaded;
    }

    public synchronized void importFile(File source, String title, boolean replace) throws IOException {
        title = title.strip();

        if (title.isEmpty()) throw new IOException("Enter a document title.");

        if (documents.containsKey(title) && !replace) throw new IOException("That title is already in use."); // Only replace an existing title if the user confirmed it

        byte[] bytes;
        try (FileInputStream in = new FileInputStream(source)) {
            bytes = in.readAllBytes();
        }

        for (byte value : bytes) {
            if (value <= 0) throw new IOException("Choose a plain ASCII text file.");
        }

        String text = new String(bytes, StandardCharsets.US_ASCII);
        // Copy the current map and add the new document. If the title already exists, put replaces the old entry
        Map<String, Document> updated = new HashMap<>(documents);
        updated.put(title, new Document(title, text));

        save(updated); 	// Update the document list only after saving succeeds
        documents = updated;
    }

    private void save(Map<String, Document> updated) throws IOException {
        File temp = File.createTempFile("documents-", ".tmp", saveFile.getParentFile()); // Write to a temporary file first to protect the existing save.

        try {
            try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(temp))) {
                out.writeInt(updated.size());

                for (Document document : updated.values()) {
                    byte[] bytes = document.text().getBytes(StandardCharsets.US_ASCII);
                    out.writeUTF(document.title());
                    out.writeInt(bytes.length);
                    out.write(bytes);
                }
            }
            if (!temp.renameTo(saveFile)) throw new IOException("Could not save the document collection.");

        } finally {
            temp.delete();
        }
    }
}
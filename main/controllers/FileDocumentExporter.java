package controllers;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;

import models.Document;

/** Writes a complete ASCII copy. */
public final class FileDocumentExporter implements DocumentExporter {

    @Override
    public void export(Document document, Path destination) throws IOException {
        if (document == null || destination == null) {
            throw new NullPointerException("document and destination are required");
        }

        // Reject non-ASCII instead of replacing it.
        byte[] content;
        try {
            ByteBuffer encoded = StandardCharsets.US_ASCII.newEncoder()
                    .encode(CharBuffer.wrap(document.text()));
            content = new byte[encoded.remaining()];
            encoded.get(content);
        } catch (CharacterCodingException e) {
            throw new IOException("Document contains characters outside ASCII", e);
        }

        Path target = destination.toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), ".local-search-", ".tmp");
        try {
            Files.write(temporary, content);
            try {
                Files.move(temporary, target,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}

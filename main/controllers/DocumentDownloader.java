package controllers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import models.Document;

/**
 * Saves an imported document to a file, byte for byte (use case 5).
 *
 * <p>The store keeps only the text, not the original file, so the bytes are rebuilt from the
 * text. The rebuild is exact only because import decodes files as ISO-8859-1. See
 * {@link #writeExact(Document, Path)}.
 *
 * <p>{@link #downloadAsync} runs the write on the supplied executor, so a large file never
 * blocks the event thread.
 */
public final class DocumentDownloader {

    private final Executor executor;

    /**
     * @param executor runs the file writes; must not be null
     * @throws NullPointerException if {@code executor} is null
     */
    public DocumentDownloader(Executor executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /**
     * Writes the document to {@code target} on the executor.
     *
     * @param doc    the document to save; must not be null
     * @param target the file to create or overwrite; must not be null
     * @return a future that completes with {@code target} after the file is written; it
     *         completes exceptionally with an {@link UncheckedIOException} if the write fails,
     *         and the original {@link IOException} is its cause
     * @throws NullPointerException if an argument is null
     */
    public CompletableFuture<Path> downloadAsync(Document doc, Path target) {
        Objects.requireNonNull(doc, "doc");
        Objects.requireNonNull(target, "target");
        return CompletableFuture.supplyAsync(() -> {
            writeExact(doc, target);
            return target;
        }, executor);
    }

    /**
     * Writes the document's text to {@code target} as ISO-8859-1 bytes.
     *
     * <p>Import decodes files as ISO-8859-1, which maps each byte 0 to 255 to exactly one
     * char. Encoding with the same charset maps each char back to the same byte, so the file
     * is byte-identical to the original. That round trip is why this charset is used here and
     * not UTF-8, which would change every byte above 127.
     *
     * @param doc    the document to save; must not be null
     * @param target the file to create or overwrite; must not be null
     * @throws IllegalStateException if the text contains a char above 255; such text could
     *                               not be written back byte for byte, so nothing is written
     * @throws UncheckedIOException  if the file cannot be written
     */
    public static void writeExact(Document doc, Path target) {
        // Encode before opening the file, so a bad char leaves no partial file behind.
        byte[] bytes = encodeExact(doc.text());
        try {
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Encodes text to bytes, refusing any char that ISO-8859-1 cannot hold.
     *
     * <p>{@link String#getBytes} silently replaces an unmappable char with '?'. That would
     * corrupt the copy without any error, so the check fails loudly instead.
     *
     * @param text the text to encode
     * @return one byte per char
     * @throws IllegalStateException if a char is above 255
     */
    static byte[] encodeExact(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c > 0xFF) {
                throw new IllegalStateException(
                        "char U+" + Integer.toHexString(c).toUpperCase() + " at index " + i
                                + " cannot be written as ISO-8859-1");
            }
        }
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }
}

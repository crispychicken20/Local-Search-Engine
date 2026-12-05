package controllers;

import java.io.IOException;
import java.nio.file.Path;

import models.Document;

/** Saves a document to a path. */
@FunctionalInterface
public interface DocumentExporter {
    void export(Document document, Path destination) throws IOException;
}

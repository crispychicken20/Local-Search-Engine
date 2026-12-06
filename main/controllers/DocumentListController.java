package controllers;

import java.util.List;
import java.util.Objects;

import models.Document;
import models.DocumentLibrary;
import views.DocumentListView;

/**
 * The controller for the document library/view. Handles constructing
 * the controller used in the GUI, plus calling the delete and refreshes of 
 * the Library/view. 
 */
public final class DocumentListController {


    private final DocumentLibrary library;
    private final DocumentListView view;

    public DocumentListController(DocumentLibrary library,
                                  DocumentListView view) {
    	
        this.library = Objects.requireNonNull(library);
        this.view = Objects.requireNonNull(view);

        view.onDelete(this::requestDelete);
        refresh();
    }

    public void refresh() {
        view.setDocuments(library.documents());
    }

    private void requestDelete() {
        List<Document> selected = view.checkedDocuments();

        view.showDeleteConfirmation(selected, () -> {
            library.removeAll(selected);
            refresh();
        });
    }
}
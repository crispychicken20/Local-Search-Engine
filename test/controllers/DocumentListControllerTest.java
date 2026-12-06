package controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import models.Document;
import models.DocumentLibrary;
import views.DocumentListView;

class DocumentListControllerTest {
	
	/**
	 * A test for ensuring that when the library is displayed again (in this case by
	 * refreshing the view via the creation of a new view) it displays new documents added
	 */
    @Test
    void refreshDocumentsDisplayTest() {
        Document first = new Document("First", "one");
        Document second = new Document("Second", "two");

        DocumentLibrary library = new DocumentLibrary();
        library.addAll(List.of(second, first));

        FakeDocumentListView view = new FakeDocumentListView();

        new DocumentListController(library, view);

        assertEquals(
                List.of(first, second),
                view.displayedDocuments);
    }

    /**
     * A test for ensuring that when a document is removed from the library, 
     * it's removed from the view too. 
     */
    @Test
    void confirmedDeletionTest() {
        Document keep = new Document("Keep", "keep");
        Document remove = new Document("Remove", "remove");

        DocumentLibrary library = new DocumentLibrary();
        library.addAll(List.of(keep, remove));

        FakeDocumentListView view = new FakeDocumentListView();
        view.selectedDocuments = List.of(remove);

        new DocumentListController(library, view);

        // Simulate clicking the Delete button.
        view.clickDeleteButton();

        // Simulate confirming the dialog.
        view.confirmDeletion();

        assertEquals(
                List.of(keep),
                library.documents());

        assertEquals(
                List.of(keep),
                view.displayedDocuments);
    }

    /**
     * A test for ensuring that if a deletion occurs but is cancelled, the 
     * document is not deleted. 
     */
    @Test
    void cancelledDeletionTest() {
        Document keep = new Document("Keep", "keep");
        Document remove = new Document("Remove", "remove");

        DocumentLibrary library = new DocumentLibrary();
        library.addAll(List.of(keep, remove));

        FakeDocumentListView view = new FakeDocumentListView();
        view.selectedDocuments = List.of(remove);

        new DocumentListController(library, view);

        // Simulate clicking Delete, but do not confirm.
        view.clickDeleteButton();

        assertTrue(view.confirmationWasShown);

        assertEquals(
                List.of(keep, remove),
                library.documents());
    }

    /**
     * A class made for the tests which simulates a UI and UI actions. 
     */
    private static final class FakeDocumentListView
            implements DocumentListView {

        private List<Document> displayedDocuments = List.of();
        private List<Document> selectedDocuments = List.of();

        private Runnable deleteAction;
        private Runnable confirmationAction;

        private boolean confirmationWasShown;

        @Override
        public void setDocuments(List<Document> documents) {
            displayedDocuments = new ArrayList<>(documents);
        }

        @Override
        public List<Document> checkedDocuments() {
            return selectedDocuments;
        }

        @Override
        public void onDelete(Runnable action) {
            deleteAction = action;
        }

        @Override
        public void showDeleteConfirmation(
                List<Document> documents,
                Runnable confirmedAction) {

            confirmationWasShown = true;
            confirmationAction = confirmedAction;
        }

        void clickDeleteButton() {
            deleteAction.run();
        }

        void confirmDeletion() {
            confirmationAction.run();
        }
    }
}
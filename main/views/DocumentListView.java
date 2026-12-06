package views;

import java.util.List; 

import models.Document; 

/**
 * An interface that is used for the panel display in the GUI. 
 * Has 3 methods for setting the document list, presenting a delete confirmation, 
 * and a method for what to do when a document is deleted. 
 * Also includes a List for documents that are marked for deletion. 
 */
public interface DocumentListView {

	void setDocuments(List<Document> documents); 
	
	List<Document> checkedDocuments(); 
	
	void showDeleteConfirmation(
			List<Document> documents, Runnable confirmedAction);
	
	void onDelete(Runnable action); 
}

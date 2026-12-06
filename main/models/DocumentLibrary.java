package models;

import java.util.*; 
/**
 * The model for holding all the documents and dealing with adding/removing
 * documents. 
 */

public final class DocumentLibrary {
	/**
	 * a comparator for the purposes of putting documents in order by title. 
	 */
	private static final Comparator<Document> BY_TITLE =
			Comparator.comparing(
					Document::title, String.CASE_INSENSITIVE_ORDER)
					.thenComparing(Document::title);
	
	/**
	 * a simple arraylist for holding the documents
	 */
	private final List <Document> documents = new ArrayList<>();
	
	/**
	 * method for adding a document
	 * @param document a document object to be added
	 */
	public void add (Document document) {
		documents.add(Objects.requireNonNull(document));
		}
	
	/**
	 * method for adding several documents
	 * @param documents a collection of documents to be added
	 */
	public void addAll(Collection<Document> documents) {
		documents.forEach(this::add);
	}
	
	/**
	 * A list of documents that gets sorted by title. 
	 * @return list of documents, sorted.
	 */
	public List<Document> documents(){
		return documents.stream().sorted(BY_TITLE).toList(); 
	}
	
	/**
	 * method for removing several documents from the table (called with check box
	 * removal methods. 
	 * @param documentsToRemove all the documents to be removed (check boxes)
	 */
	public void removeAll(Collection<Document> documentsToRemove) {
		documents.removeAll(documentsToRemove); 
	}
	
	/**
	 * getter method for the number of documents in the library. 
	 * @return size of documents aka number of documents in library. 
	 */
	public int size() {
		return documents.size(); 
	}
	
}
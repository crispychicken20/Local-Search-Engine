package models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame; 

import java.util.List; 

import org.junit.jupiter.api.Test;

public class DocumentLibraryTest {

	/**
	 * Test for making sure that, no matter what order documents are added, 
	 * they're always ordered alphabetically by title in the library. 
	 */
	@Test
	void documentsReturnedByTitleTest() {
		Document charlie = new Document ("Charlie", "c"); 
		Document alpha = new Document ("Alpha", "a"); 
		Document bravo = new Document ("Bravo", "b"); 
		
		DocumentLibrary library = new DocumentLibrary(); 
		library.addAll(List.of(charlie, alpha, bravo));
		
		assertEquals(List.of(alpha, bravo, charlie), library.documents());
	}
	/**
	 * Test checking that the removeAll command for document library works correctly.
	 */
	
	@Test
	void removeAllTest() {
		Document keep = new Document ("Keep", "keep");
		Document removeOne = new Document("Remove One", "one"); 
		Document removeTwo = new Document("Remove Two", "two"); 
		
		DocumentLibrary library = new DocumentLibrary(); 
		library.addAll(List.of(keep, removeOne, removeTwo));
		
		library.removeAll(List.of(removeOne, removeTwo));
		
		assertEquals(List.of(keep), library.documents());
		assertEquals(1, library.size());
		assertSame(keep, library.documents().get(0));
	}
	
	/**
	 * Test for seeing what happens when we try to remove nothing from the library
	 * Ideally, nothing happens, and the library stays the same.
	 */
	@Test 
	void emptyCollectionRemovalTest() {
		Document document = new Document ("Document", "text"); 
		
		DocumentLibrary library = new DocumentLibrary(); 
		library.add(document);
		
		library.removeAll(List.of());
		
		assertEquals(List.of(document), library.documents()); 
	}
}

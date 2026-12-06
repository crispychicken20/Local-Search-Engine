package views;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List; 

import org.junit.jupiter.api.Test; 

import models.Document; 

public class DocumentTableModelTest {
	

	/**
	 * Test making sure that the constructed document table has 3 columns for 
	 * Documents, the preview, and for the delete checkbox.  
	 */
	@Test
	void threeColumnsTest() {
		DocumentTableModel model = new DocumentTableModel(); 
		
		assertEquals(3, model.getColumnCount());
		assertEquals("Document", model.getColumnName(0));
		assertEquals("Preview", model.getColumnName(1));
		assertEquals("Delete", model.getColumnName(2));
	}
	
	/**
	 * A test to ensure that when there's more than 500 characters in a document, 
	 * the preview correctly only shows the first ~500 characters (minus 3 for the
	 * elipses)
	 */
	@Test
	void previewCharacterLimitTest() {
		String text = "a".repeat(600); 
		Document document = new Document("Long document", text); 
		
		DocumentTableModel model = new DocumentTableModel(); 
		model.setDocuments(List.of(document));
		
		String preview = (String) model.getValueAt(0, 1); 
		
		assertEquals (500, preview.length());
		assertTrue(preview.endsWith("..."));
		
	}
	
	/**
	 * A test ensuring that the preview doesn't show line breaks 
	 * that are present in the original document. 
	 */
	@Test
	void previewLineBreaksTest() {
		Document document = new Document("Document", 
				"first line\nsecond line\t third line");
		
		DocumentTableModel model = new DocumentTableModel(); 
		model.setDocuments(List.of(document));
		
		assertEquals("first line second line third line", model.getValueAt(0, 1));
	}
	
	/**
	 * a test making sure that the checkedDocuments method works as intended, 
	 * and finds any documents whose deletion checkbox is checked. 
	 */
	@Test
	void deletionSelectionTest() {
		Document first = new Document ("First", "one");
		Document second = new Document("Second", "two");
		
		DocumentTableModel model = new DocumentTableModel();
        model.setDocuments(List.of(first, second));

        assertTrue(model.isCellEditable(0, 2));
        assertFalse(model.isCellEditable(0, 0));

        model.setValueAt(true, 1, 2);

        assertEquals(List.of(second), model.checkedDocuments());
	}
	/**
	 * This tests whether replacing an old document with a new doucment will remove
	 * the old selection for deletion.
	 */
	@Test
	void documentReplacementRemovalTest() {
		Document oldDocument = new Document("Old", "old");
		Document newDocument = new Document("New", "new"); 
		
		DocumentTableModel model = new DocumentTableModel(); 
		model.setDocuments(List.of(oldDocument));
		model.setValueAt(true, 0, 2);
		
		model.setDocuments(List.of(newDocument));
		
		assertEquals(List.of(), model.checkedDocuments());
		assertEquals("New", model.getValueAt(0, 0));
	}
}

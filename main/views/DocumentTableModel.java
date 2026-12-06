package views;

import java.util.*; 

import javax.swing.table.AbstractTableModel; 

import models.AsciiText; 
import models.Document; 

/**
 * The class for the table model that the GUI uses for handling document viewing
 * and deletion. Has many of the same methods from the interface, and extends 
 * an abstract table model. 
 */
public final class DocumentTableModel extends AbstractTableModel {

	private static final String[] COLUMNS = {
			"Document", "Preview", "Delete"
	};
	
	private final List<Document> documents = new ArrayList<>(); 
	private final List<Boolean> checked = new ArrayList<>(); 
	
	public void setDocuments(List<Document> newDocuments) {
		documents.clear(); 
		documents.addAll(newDocuments); 
		
		checked.clear();
		for (int i = 0; i < documents.size(); i++) {
			checked.add(false);
		}
		
		fireTableDataChanged(); 
	}
	
	public List<Document> checkedDocuments(){
		List<Document> result = new ArrayList<>(); 
		
		for (int i = 0; i < documents.size(); i++) {
			if (checked.get(i)) {
				result.add(documents.get(i));
			}
		}
		
		return result; 
	}
	
	public void clearChecks() {
	    for (int i = 0; i < checked.size(); i++) {
	        checked.set(i, false);
	    }

	    fireTableDataChanged();
	}
	/**
	 * Gets the document at a specified row
	 * @param row Row of the table
	 * @return document object at specified row 
	 */
	 public Document documentAt(int row) {
	        return documents.get(row);
	    }

	 /**
	  * returns number of documents (and number of rows)
	  */
	    @Override
	    public int getRowCount() {
	        return documents.size();
	    }

	    /**
	     * gets number of columns, should only be 3. 
	     */
	    @Override
	    public int getColumnCount() {
	        return COLUMNS.length;
	    }

	    /**
	     * Gets names of columns. 0 = Document, 1 = Preview, 2 = Delete
	     */
	    @Override
	    public String getColumnName(int column) {
	        return COLUMNS[column];
	    }

	    /**
	     * gets the class of a column, be it string or boolean
	     */
	    @Override
	    public Class<?> getColumnClass(int column) {
	        return column == 2 ? Boolean.class : String.class;
	    }

	    /**
	     * checks if a cell is editable, which should ONLY be the third column
	     */
	    @Override
	    public boolean isCellEditable(int row, int column) {
	        return column == 2;
	        }

	    /**
	     * Returns the object in a cell. If we try to locate something outside the table, 
	     * throws an out of bounds exception. 
	     */
	    @Override
	    public Object getValueAt(int row, int column) {
	        Document document = documents.get(row);

	        return switch (column) {
	            case 0 -> document.title();
	            case 1 -> preview(document.text());
	            case 2 -> checked.get(row);
	            default -> throw new IndexOutOfBoundsException(column);
	        };
	    }

	    /**
	     * Sets the value at a cell, specifically any particular checkbox 
	     * in the table. 
	     */
	    @Override
	    public void setValueAt(Object value, int row, int column) {
	        if (column == 2 && value instanceof Boolean selected) {
	            checked.set(row, selected);
	            fireTableCellUpdated(row, column);
	        }
	    }

	    /**
	     * A string class for the previews shown. Shows the first ~500 characters,
	     * plus elipses. 
	     */
	    private static String preview(String text) {
	        String flattened = AsciiText.flattenWhitespace(text).replaceAll(" +", " ");

	        if (flattened.length() <= 500) {
	            return flattened;
	        }

	        return flattened.substring(0, 497) + "...";
	    }
}

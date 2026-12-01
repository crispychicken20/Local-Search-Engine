package views;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.JPanel;

import org.junit.jupiter.api.Test;

/**
 * Tests the tab logic by calling the same methods the close button calls. Nothing is clicked,
 * so these tests run headless.
 */
class SearchTabsTest {

    @Test
    void openTabNamesTheTabWithTheSearchTermAndSelectsIt() {
        SearchTabs tabs = new SearchTabs();
        JPanel content = new JPanel();

        tabs.openTab("computer algorithm", content);

        assertEquals(1, tabs.tabCount());
        assertEquals("computer algorithm", tabs.titleAt(0));
        assertSame(content, tabs.selected());
    }

    @Test
    void closeTabRemovesOnlyThatTab() {
        SearchTabs tabs = new SearchTabs();
        JPanel first = new JPanel();
        JPanel second = new JPanel();
        tabs.openTab("first", first);
        tabs.openTab("second", second);

        assertTrue(tabs.closeTab(first));

        assertEquals(1, tabs.tabCount());
        assertEquals("second", tabs.titleAt(0));
    }

    @Test
    void closingTheLastTabLeavesNoTabSelected() {
        SearchTabs tabs = new SearchTabs();
        JPanel only = new JPanel();
        tabs.openTab("only", only);

        assertTrue(tabs.closeTab(only));

        assertEquals(0, tabs.tabCount());
        assertNull(tabs.selected());
    }

    @Test
    void closingAComponentThatHasNoTabReturnsFalseAndChangesNothing() {
        SearchTabs tabs = new SearchTabs();
        tabs.openTab("kept", new JPanel());

        assertFalse(tabs.closeTab(new JPanel()));

        assertEquals(1, tabs.tabCount());
    }
}

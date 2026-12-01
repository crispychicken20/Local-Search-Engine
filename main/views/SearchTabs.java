package views;

import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.util.Objects;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

/**
 * The closable search-tab area on the right of the main frame.
 *
 * <p>
 * Each search gets its own tab, named with the search term. Closing a tab
 * removes only
 * that tab. This class has no dependency on the search engine or on the frame,
 * so a tab can
 * hold any component, and the tests can run without a display.
 */
public final class SearchTabs {

    private final JTabbedPane tabs = new JTabbedPane();

    /**
     * Adds a closable tab named {@code title} that shows {@code content}, and
     * selects it.
     *
     * @param title   the tab name, normally the search term
     * @param content the component the tab shows
     * @throws NullPointerException if either argument is null
     */
    public void openTab(String title, JComponent content) {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(content, "content");
        tabs.addTab(title, content);
        // The close button lives in a custom tab header, because a plain tab title
        // cannot
        // hold a button. The title is still stored on the tab so titleAt() can report
        // it.
        tabs.setTabComponentAt(tabs.indexOfComponent(content), closeHeader(title, content));
        tabs.setSelectedComponent(content);
    }

    /**
     * Removes the tab that shows {@code content}. Called by the tab's close button.
     *
     * @param content the component shown by the tab to close
     * @return true if a tab was removed, false if no tab shows that component
     */
    public boolean closeTab(Component content) {
        int index = tabs.indexOfComponent(content);
        if (index < 0) {
            return false;
        }
        tabs.removeTabAt(index);
        return true;
    }

    /**
     * @return how many search tabs are open
     */
    public int tabCount() {
        return tabs.getTabCount();
    }

    /**
     * @param index a tab index from 0 to {@link #tabCount()} - 1
     * @return the tab name at {@code index}
     */
    public String titleAt(int index) {
        return tabs.getTitleAt(index);
    }

    /**
     * @return the component of the selected tab, or null when no tab is open
     */
    public Component selected() {
        return tabs.getSelectedComponent();
    }

    /**
     * @return the Swing component to place in the frame layout
     */
    public JComponent view() {
        return tabs;
    }

    /**
     * Builds a tab header with the title and a small close button.
     *
     * @param title   the text shown in the header
     * @param content the component the close button removes
     * @return the header panel
     */
    private JPanel closeHeader(String title, JComponent content) {
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        header.setOpaque(false);
        header.add(new JLabel(title));

        JButton close = new JButton("x");
        close.setMargin(new Insets(0, 4, 0, 4));
        close.setFocusable(false);
        close.setToolTipText("Close search");
        close.addActionListener(e -> closeTab(content));
        header.add(close);
        return header;
    }
}

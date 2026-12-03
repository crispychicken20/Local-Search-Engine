# Local Search Engine: Design Doc (Use Cases 4 and 5)

This section covers **use case 4** (read a document with highlights and Previous/Next) and **use case 5** (download a document). Use cases 1 to 3 are documented in their own sections.

## 1. Goals

- The viewer shows the full text of a document with every match highlighted.
- The current match is visibly different from the other matches, and the status line reads "3 of 17 matches".
- Previous and Next move between matches and wrap around at the ends.
- Download writes a copy whose bytes are identical to the stored text.
- No step blocks the event thread. Finding matches, reading the file and writing the file all run on the executor.

Performance targets (to be measured in the tests, not guessed):

| Step | Target |
|------|--------|
| Viewer appears after a document is chosen (match finding included), 1 MB document | under 300 ms on a typical laptop |
| Previous or Next, with the viewer already open | under 16 ms (one frame), no executor hop |
| Download of a 1 MB document | under 500 ms, dialog stays responsive while writing |

These are comparable to a browser's find-in-page on a document of the same size. Numbers are revisited after the first working build.

## 2. Non-goals

- No editing of the text. Imported documents are immutable (see `models/Document`).
- No formatting: no fonts, images, or HTML rendering. The text is shown as plain text.
- No search inside the viewer. The viewer receives its matches from the search (use case 2) and never searches for itself.
- No download of search results or of several documents at once.

## 3. Use Case 4: Read a Document with Highlights

### 3.1 Sequence

```mermaid
sequenceDiagram
    actor User
    participant Tab as SearchTabPanel
    participant Latest as LatestRequest
    participant Engine as SearchEngine
    participant Viewer as DocumentViewerPanel
    participant Ctrl as DocumentViewerController
    participant Nav as MatchNavigator
    participant Frame as MainFrame

    User->>Tab: picks a document in the dropdown
    Tab->>Latest: ticket = begin()
    Tab->>Engine: findMatchesAsync(doc, query)
    Note over Engine: runs on the executor, not the event thread
    Engine-->>Tab: future completes with List of Match
    Tab->>Tab: invokeLater back to the event thread
    alt ticket is still current
        Tab->>Ctrl: new DocumentViewerController(doc, matches)
        Ctrl->>Nav: new MatchNavigator(matches)
        Tab->>Viewer: new DocumentViewerPanel(ctrl)
        Tab->>Frame: openSearchTab(query, viewer)
    else a newer selection has begun
        Tab->>Tab: discard this result
    end

    User->>Viewer: clicks Next
    Viewer->>Ctrl: next()
    Ctrl->>Nav: next()
    Nav-->>Ctrl: Match
    Ctrl-->>Viewer: Match to highlight
    Viewer->>Viewer: move the current highlight and update status
```

### 3.2 Class Diagram

```mermaid
classDiagram
    direction LR
    class DocumentViewerPanel {
        -JTextArea textArea
        -JLabel status
        -DocumentViewerController controller
        +showCurrent()
    }
    class DocumentViewerController {
        -Document document
        -MatchNavigator navigator
        +Optional~Match~ next()
        +Optional~Match~ previous()
        +String statusText()
    }
    class MatchNavigator {
        -List~Match~ matches
        -int current
        +next() Optional~Match~
        +previous() Optional~Match~
        +statusText() String
    }
    class Document {
        <<immutable>>
        +String title()
        +String text()
    }
    class Match {
        <<record>>
        +int start()
        +int end()
    }
    class SearchEngine {
        +findMatchesAsync(Document, String) CompletableFuture
    }
    DocumentViewerPanel --> DocumentViewerController
    DocumentViewerController --> Document
    DocumentViewerController --> MatchNavigator
    MatchNavigator --> Match
    SearchEngine ..> Match : creates
```

`DocumentViewerController` and `MatchNavigator` never touch Swing. The panel is the only class that does, so the controller can be tested by calling the same methods the buttons call.

### 3.3 Chosen Solution

- **Viewer component:** a read-only `JTextArea` holding `document.text()`, with a `DefaultHighlighter` for the highlights. A single text component keeps scrolling, selection, and copy working without extra code.
- **Highlight offsets:** `Match` offsets come from `Document.searchText()`, which has the same length and character positions as `text()`. So a match found in the search form highlights the right characters in the original text with no mapping.
- **Navigation:** `DocumentViewerController` owns a `MatchNavigator` (from use case 2) and only forwards `next()` and `previous()`. The circular wrap-around logic is in one place.
- **Scroll:** after each move, the panel scrolls the current match into view with `modelToView2D`.

**Why this design:** it keeps the MVC split (model, controller, view), keeps the viewer free of search logic (the panel takes its matches as input), and reuses the navigator rather than writing a second one.

### 3.4 Alternatives Considered

| Alternative | Why it was not chosen |
|-------------|------------------------|
| Render matches as HTML in a `JEditorPane` | Needs HTML escaping of the whole document, and large documents render slowly. Offsets from the search form would also need translating into HTML positions. |
| Run the search again inside the viewer | Duplicates the work of use case 2 and gives the viewer a second source of truth for match positions. |
| Load the text into Swing on the event thread when the document is imported | Large documents would freeze the window while loading. Import belongs on the executor (case 1). |
| Scroll-only navigation with no Previous/Next | Does not meet the use case. Users cannot step through matches in a long document. |

## 4. Use Case 5: Download a Document

### 4.1 Sequence

```mermaid
sequenceDiagram
    actor User
    participant Viewer as DocumentViewerPanel
    participant Chooser as JFileChooser
    participant Dl as DocumentDownloader
    participant Exec as Executor
    participant Dlg as JOptionPane

    User->>Viewer: clicks Download
    Viewer->>Chooser: showSaveDialog (modal dialog, allowed by Nov 9 change)
    Chooser-->>Viewer: chosen Path
    Viewer->>Dl: downloadAsync(document, path)
    Dl->>Exec: write task
    Exec->>Exec: Files.write(path, text bytes as ISO-8859-1)
    Exec-->>Viewer: future completes
    Viewer->>Dlg: invokeLater, show "Saved" or the error
```

### 4.2 Class Diagram

```mermaid
classDiagram
    class DocumentViewerPanel {
        +onDownload()
    }
    class DocumentDownloader {
        -ExecutorService executor
        +CompletableFuture~Path~ downloadAsync(Document, Path)
        +static void writeExact(Document, Path)
    }
    class Document {
        <<immutable>>
        +String text()
    }
    DocumentViewerPanel --> DocumentDownloader
    DocumentDownloader --> Document
```

### 4.3 Chosen Solution

- **Byte-exact copy:** the document text is written with `StandardCharsets.ISO_8859_1`. That charset maps every byte 0 to 255 to one char and back, so writing the text reproduces the original bytes.
- **Decoding on import:** the byte round trip only holds if import decodes the file with `ISO_8859_1` too. Case 1 must follow this rule, and the download test checks it with a file that contains bytes above 127.
- **Dialog and worker:** the save dialog is a modal `JFileChooser`. The write runs on the executor and the result comes back through `SwingUtilities.invokeLater`, so the window keeps responding while a large file is written.

**Why this design:** the store keeps only text (the file on disk may have moved or been deleted), so the download must rebuild the bytes from the text. ISO-8859-1 is the only common charset where that rebuild is exact for any input.

### 4.4 Alternatives Considered

| Alternative | Why it was not chosen |
|-------------|------------------------|
| Write as UTF-8 | Changes the bytes of any non-ASCII input, so the copy is not byte-exact. |
| Copy the original file with `Files.copy` | The store holds text, not the original file, and the original may be gone. |
| Write on the event thread | A large write freezes the window. This breaks the rule that nothing may freeze the UI. |

## 5. Implementation Notes

**Class skeletons (this section):**

- `controllers/DocumentStore` (interface) and `controllers/InMemoryDocumentStore`: a stand-in until cases 1 and 3 supply the real store. `put` replaces by title.
- `controllers/LatestRequest`: the stale-result guard (see 5.1).
- `controllers/DocumentViewerController`: wraps one document and its matches, and delegates navigation to `MatchNavigator`.
- `controllers/DocumentDownloader`: the byte-exact write (see 5.2).
- `views/DocumentViewerPanel`: the highlights, Previous/Next, status text, and the Download button. It searches nothing.
- `views/SearchTabPanel`: the document dropdown. It opens the viewer tab through `MainFrame.openSearchTab`.

**Tricky pieces (documented in code with comments):**

1. **Highlight swap.** Moving to the next match removes the old current-match highlight and adds the new one. Both steps happen on the event thread in one method, so a repaint never shows two current matches.
2. **Stale-result guard (`LatestRequest`).** Each document selection takes a ticket with `begin()`. When the match list comes back, the result is shown only if `isCurrent(ticket)` is still true. Without this guard, clicking A and then B quickly could open a tab for A after B.
3. **Byte round trip (`DocumentDownloader`).** ISO-8859-1 on both import and download (see 4.3). A test writes a file with bytes 0x80 to 0xFF, imports it, downloads it, and compares the bytes.
4. **Thread hops.** Executor work never touches Swing. Every result goes back to the event thread with `SwingUtilities.invokeLater`, and the panel checks the ticket before it changes any component.

**Tests:** each test calls the method a button calls (for example `next()` or `downloadAsync`). No test clicks a button, so the tests run without a display and do not depend on component layout.

## 6. Adjustments: Nov 9 Requirement Change

The Nov 9 change is final and affects this section:

- **One main frame.** The viewer is a closable tab on the right of the main frame. It is not a separate window.
- **Closable search tabs on the right.** Each search opens its own tab, named with the search term. Closing a tab removes only that tab.
- **Dialogs are allowed.** The save dialog (`JFileChooser`) and result messages (`JOptionPane`) may open. They must not run the work behind them.
- **Nothing may freeze the UI.** Every search, match finding, and file write runs on the executor.

## 7. Open Questions

- **Dropdown contents.** Does the search tab's dropdown list only documents that match the query, or all documents? The Nov 9 text says "all documents", so the team must confirm before commit 7.
- **Design doc filename.** This file is `design/design_doc.md`, without a space, so GitHub links need no `%20` encoding.

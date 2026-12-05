# Local Search Engine: Design Doc (Use Cases 4 and 5)

This section covers **use case 4** (read a document with highlights and Previous/Next) and **use case 5** (download a document). Use cases 1 to 3 are documented in their own sections.

## 1. Goals

- The viewer shows the full text of a document with every match highlighted.
- The current match is visibly different from the other matches, and the status line reads "3 of 17 matches".
- Previous and Next move between matches and wrap around at the ends.
- Download writes the document text to a file through the team's exporter. Text that cannot be written (any character outside ASCII) is refused with a message. It is never silently replaced.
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
        Tab->>Viewer: new DocumentViewerPanel(ctrl, executor, exporter)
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
    participant Exec as Executor
    participant Exp as FileDocumentExporter
    participant Dlg as JOptionPane

    User->>Viewer: clicks Download
    Viewer->>Chooser: showSaveDialog (modal dialog, allowed by Nov 9 change)
    Chooser-->>Viewer: chosen Path
    Viewer->>Exec: does the file already exist (quick check)
    Exec-->>Viewer: result, back on the event thread
    opt file already exists
        Viewer->>Dlg: Replace the existing file? (Yes or No)
    end
    Viewer->>Exec: save task
    Exec->>Exp: export(document, path)
    Note over Exp: refuses non-ASCII text, then writes a temp file and moves it into place
    Exp-->>Viewer: future completes, or fails with the IOException as its cause
    Viewer->>Dlg: invokeLater, show "Saved to" the path or the error
```

### 4.2 Class Diagram

```mermaid
classDiagram
    class DocumentViewerPanel {
        -Executor executor
        -DocumentExporter exporter
        +onDownload()
    }
    class DocumentExporter {
        <<interface>>
        +export(Document, Path) void
    }
    class FileDocumentExporter {
        +export(Document, Path) void
    }
    class Document {
        <<immutable>>
        +String text()
    }
    DocumentViewerPanel --> DocumentExporter
    FileDocumentExporter ..|> DocumentExporter
    DocumentExporter --> Document
```

### 4.3 Chosen Solution

- **Team exporter:** the viewer saves through the team's `DocumentExporter` interface, implemented by `FileDocumentExporter` (merged from `origin/main`). There is one save path in the app. The team's `DocumentReaderPanel` uses the same exporter.
- **ASCII copy:** the exporter encodes the text as US-ASCII before it opens any file. A character outside ASCII fails the save with an `IOException`, and no file is created. A replaced character never reaches the disk.
- **Safe write:** the bytes go to a temp file in the target folder, which is then moved over the target. A failed write leaves no partial file at the target.
- **Overwrite check:** if the target already exists, the viewer asks before replacing it. The exporter replaces without asking, so the check happens in the viewer first.
- **Dialog and worker:** the save dialog is a modal `JFileChooser`. The existence check and the write run on the executor, and the result comes back through `SwingUtilities.invokeLater`, so the window keeps responding while a large file is written.

**Why this design:** the store keeps only text (the file on disk may have moved or been deleted), so the download rebuilds the file from the text. The team's import and exporter already use US-ASCII, so the two sides agree. Using the team's exporter avoids a second, byte-exact save path. The cost is that text with characters outside ASCII cannot be downloaded yet (see Open Questions).

### 4.4 Alternatives Considered

| Alternative | Why it was not chosen |
|-------------|------------------------|
| Write as ISO-8859-1, so any imported bytes round-trip exactly | This was the design before the team's version was merged. It needs import (case 1) and the exporter to change from US-ASCII, and the team has already merged US-ASCII code. It is kept as an open question. |
| Write as UTF-8 | Still changes the bytes of non-ASCII input. It would need the same import change as ISO-8859-1, and the team's code is ASCII. |
| Keep our own `DocumentDownloader` next to the team's exporter | Two save paths in one app, with different rules for non-ASCII text. Dropped. |
| Copy the original file with `Files.copy` | The store holds text, not the original file, and the original may be gone. |
| Write on the event thread | A large write freezes the window. This breaks the rule that nothing may freeze the UI. |

## 5. Implementation Notes

**Class skeletons (this section):**

- `controllers/DocumentStore`: the team's case 1 store (from `doc-import`). It keeps imported documents as text, saves them to a file, and lists them with `snapshot()`. Our in-memory stand-in was removed when the two were merged.
- `controllers/LatestRequest`: the stale-result guard (see 5.1).
- `controllers/DocumentViewerController`: wraps one document and its matches, and delegates navigation to `MatchNavigator`.
- `controllers/DocumentExporter` (interface) and `controllers/FileDocumentExporter`: the ASCII write through a temp file (see 4.3). Both come from the team's `origin/main`.
- `views/DocumentViewerPanel`: the highlights, Previous/Next, status text, and the Download button. It searches nothing.
- `views/SearchTabPanel`: the document dropdown. It opens the viewer tab through `MainFrame.openSearchTab`.

**Tricky pieces (documented in code with comments):**

1. **Highlight swap.** Moving to the next match removes the old current-match highlight and adds the new one. Both steps happen on the event thread in one method, so a repaint never shows two current matches.
2. **Stale-result guard (`LatestRequest`).** Each document selection takes a ticket with `begin()`. When the match list comes back, the result is shown only if `isCurrent(ticket)` is still true. Without this guard, clicking A and then B quickly could open a tab for A after B.
3. **Non-ASCII text (`FileDocumentExporter`).** The text is encoded before any file is opened, so a character outside ASCII fails the save and leaves no file. The viewer shows the reason in a dialog. `DocumentViewerPanelTest` saves a document containing a euro sign and checks that the target file is not created.
4. **Thread hops.** Executor work never touches Swing. Every result goes back to the event thread with `SwingUtilities.invokeLater`, and the panel checks the ticket before it changes any component.

**Tests:** each test calls the method a button calls (for example `next()`, or `startSave`, which `onDownload` calls after the dialog). No test clicks a button, so the tests run without a display and do not depend on component layout.

## 6. Adjustments: Nov 9 Requirement Change

The Nov 9 change is final and affects this section:

- **One main frame.** The viewer is a closable tab on the right of the main frame. It is not a separate window.
- **Closable search tabs on the right.** Each search opens its own tab, named with the search term. Closing a tab removes only that tab.
- **Dialogs are allowed.** The save dialog (`JFileChooser`) and result messages (`JOptionPane`) may open. They must not run the work behind them.
- **Nothing may freeze the UI.** Every search, match finding, and file write runs on the executor.

## 7. Open Questions

- **Dropdown contents.** Does the search tab's dropdown list only documents that match the query, or all documents? The search tab currently lists matching documents, as the plan says. The Nov 9 text says "all documents", so the team must confirm before the search tab is merged.
- **Which reader stays.** The team's `DocumentReaderPanel` (opened by `MainFrame.openDocumentTab`) and our `DocumentViewerPanel` both have a Download button. Only the viewer has highlights and Previous/Next. One of them should go, or the reader should be folded into the viewer.
- **Non-ASCII text.** Import (case 1, on the `doc-import` branch) decodes with US-ASCII, so characters above 127 are lost at import, and downloads refuse text that has them. If the course needs exact copies of non-ASCII files, both import and the exporter must change to ISO-8859-1 (see 4.4). The team must decide.
- **Design doc filename.** This file is `design/design_doc.md`, without a space, so GitHub links need no `%20` encoding.

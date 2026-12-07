# Local Search Engine: Design Document

## 1. Goals and Non-Goals

### 1.1 Goals

Our Local Search Engine is a Java 17 Swing desktop application built with the **Model-View-Controller (MVC)** pattern across three packages: `models`, `controllers`, and `views`. Across all five use cases, the GUI must never freeze—file I/O and searching always run off the Swing Event Dispatch Thread (EDT).

- **Single Window with Tabs:** The application runs in one main window (`MainFrame`) split into two panes. The left pane holds the search bar and the document list (Use Cases 1 and 3). The right pane holds closable tabs (`SearchTabs`) for searches and open documents (Use Cases 2, 4, and 5).
- **Use Case 1 — Import and Save Documents:** Users import plain English US-ASCII text files (up to several megabytes) through `File > Import` and enter a title. Each title maps to one document, and documents are saved to `~/.local-search-engine.ser` so they reload when the app restarts. Imported documents are immutable read-only copies: changing or deleting the original file on disk does not affect the stored copy. Re-importing an existing title asks before replacing it, and non-ASCII files are rejected with an error message.
- **Use Case 2 — Phrase Search:** Users search across all loaded documents by entering a phrase, which opens a new closable tab named after the search term. Matching follows four rules:
  - Case is ignored for ASCII letters (`"computer ALGORITHM"` matches `"Computer Algorithm"`).
  - Spaces must match exactly (`"Computer Algorithm"` does not match `"Computer_Algorithm"` or `"Computer         Algorithm"`).
  - Contiguous substring matches are allowed inside longer text (`"Computer algorithm"` matches `"the computer algorithm"` and `"randomized computer algorithms"`).
  - Altered or split words do not match (`"Computer Algorithms"` does not match `"Computing Algorithms"` or `"Computer randomized algorithms"`).
  - Matching documents are sorted alphabetically by title.
- **Use Case 3 — Document List, Deletion, and Reading:** The left table lists all documents ordered by title across three columns: **Document** (title), **Preview** (single-line snippet of up to 500 characters), and **Delete** (checkbox). Clicking **Delete selected** opens a scrollable confirmation dialog showing all checked titles before deleting them. Double-clicking a row opens that document in a read-only tab.
- **Use Case 4 — Highlighted Viewer and Match Navigation:** Picking a matching document in a search tab opens its full text with every match highlighted in yellow and the current match highlighted in orange. A status label shows the position (e.g., `"3 of 17 matches"` or `"No matches"`), and **Previous** / **Next** buttons move through matches circularly while scrolling the current match into view.
- **Use Case 5 — Download a Document:** Open document tabs provide a **Download** button that opens a save dialog, confirms before overwriting an existing file, and saves a plain US-ASCII copy. Any non-ASCII character or file error displays an error dialog instead of writing a broken file.

### 1.2 Performance Targets

Our targets are based on common desktop browser expectations (instant find-in-page navigation and sub-second local search):

| Operation                            | Workload                                       | Target                                               | Verified By                                                                   |
| ------------------------------------ | ---------------------------------------------- | ---------------------------------------------------- | ----------------------------------------------------------------------------- |
| **UI responsiveness**                | Active 3 MB download or search                 | UI responds in under 100 ms (always under 500 ms)    | `DocumentReaderPanelTest` checks EDT response `< 500 ms` during a 3 MB save   |
| **Import and reload (UC1)**          | 3 MB ASCII file                                | Under 500 ms, UI stays responsive                    | `DocumentStoreTest.importsSeveralMegabytes`                                   |
| **Phrase search (UC2)**              | ~20 MB corpus (10 documents of ~2 MB each)     | Under 1,000 ms (under 100 ms for normal small files) | `SearchEngineTest.searchesSeveralMegabytesQuickly` (`< 1000 ms`)              |
| **Open highlighted viewer (UC4)**    | 1 MB document (finding matches + highlighting) | Under 300 ms                                         | Pre-lowercased `Document.searchText()` avoids re-lowercasing on search        |
| **Previous / Next navigation (UC4)** | Any open document                              | Under 16 ms (one frame, no background hop)           | Yellow highlights painted once on open; navigation swaps one orange highlight |
| **Download document (UC5)**          | 1–3 MB ASCII file                              | Under 500 ms, UI stays responsive                    | `FileDocumentExporterTest.exportsSeveralMegabytes`                            |

### 1.3 Non-Goals

- **No GUI freezing:** Disk I/O and search scans never run on the Swing UI thread.
- **No multiple frames:** Beyond standard modal dialogs (`JFileChooser`, `JOptionPane`), everything stays in one `JFrame` using tabs.
- **No editing documents:** Imported `Document` objects are immutable.
- **No rich formatting:** No fonts, images, HTML, or binary files—only plain US-ASCII text.
- **No non-ASCII encodings:** Files containing non-ASCII bytes are rejected with an error instead of being silently modified.
- **No fuzzy or regex search:** Search only performs exact-space, case-insensitive phrase matching.
- **No searching inside the viewer or bulk export:** The viewer uses matches provided by UC2, and Download exports one document at a time.

---

## 2. Design

### 2.1 Overall Architecture & UML Class Diagram

We divide our classes into three MVC packages so our models and business logic do not depend on Swing:

- `models`**:** `Document`, `AsciiText`, `DocumentLibrary`, `Match`, `SearchResult`, `SearchOutcome`.
- `controllers`**:** `DocumentStore`, `SearchEngine`, `PhraseMatcher`, `LatestRequest`, `DocumentListController`, `DocumentViewerController`, `MatchNavigator`, `DocumentExporter`, `FileDocumentExporter`.
- `views`**:** `LocalSearchEngine`, `MainFrame`, `SearchTabs`, `SearchTabPanel`, `DocumentListView`, `DocumentListPanel`, `DocumentTableModel`, `DocumentViewerPanel`, `DocumentReaderPanel`.

**Interfaces and Polymorphism:** We use two interfaces to keep controllers and views decoupled and easy to test with fakes:

- `DocumentListView` lets `DocumentListController` update the table and request delete confirmations without depending on Swing (`DocumentListPanel` implements it in production; `FakeDocumentListView` implements it in JUnit tests).
- `DocumentExporter` is a single-abstract-method (`@FunctionalInterface`) interface implemented by `FileDocumentExporter`, allowing both `DocumentViewerPanel` and `DocumentReaderPanel` to share one export contract while tests can substitute a fake exporter.

#### Chosen Threading / Concurrency Design

- **One shared 2-thread pool:** `LocalSearchEngine.main` creates a single `Executors.newFixedThreadPool(2)` on the EDT and passes it to `MainFrame`, which shuts it down with `executor.shutdownNow()` in `windowClosed` so no worker thread outlives the window.
- **Strict thread boundary:** Every potentially slow task—loading `~/.local-search-engine.ser`, importing files, searching, finding highlight positions, checking `Files.exists`, and exporting—runs on the worker pool via `CompletableFuture` or `executor.execute(...)`. Every Swing update returns to the EDT through `SwingUtilities.invokeLater(...)`.
- **Two workers instead of one:** Using two threads lets a slow search over large documents run without blocking an import or download from starting, while keeping thread count bounded.

#### Alternatives Considered

| Alternative                                          | Why We Did Not Choose It                                                                                                                                                                        |
| ---------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Use `SwingWorker` for each background task           | Couples background work to Swing classes. Injecting a plain `Executor` keeps `controllers` Swing-free and lets JUnit tests pass `Runnable::run` or a queued executor for deterministic testing. |
| Single-threaded executor (`newSingleThreadExecutor`) | A slow search over large documents would block an import or download from starting until the search finished.                                                                                   |
| Unbounded thread pool (`newCachedThreadPool`)        | Rapidly opening multiple search tabs or file operations could spawn unnecessary threads competing for CPU and disk I/O.                                                                         |

#### System Class Diagram

```mermaid
classDiagram
    class MainFrame {
        +openSearchTab(String, JComponent)
        +openDocumentTab(Document)
    }
    class DocumentStore {
        +load()
        +importFile(File, String, boolean)
        +snapshot() List~Document~
    }
    class DocumentLibrary {
        +addAll(Collection~Document~)
        +removeAll(Collection~Document~)
        +documents() List~Document~
    }
    class DocumentListController {
        +refresh()
    }
    class DocumentListView {
        <<interface>>
        +setDocuments(List~Document~)
        +checkedDocuments() List~Document~
        +showDeleteConfirmation(List~Document~, Runnable)
        +onDelete(Runnable)
    }
    class DocumentListPanel {
        +onOpen(Consumer~Document~)
    }
    class SearchTabPanel {
        +runSearch() CompletableFuture
    }
    class SearchEngine {
        +searchAsync(String, Collection~Document~) CompletableFuture
        +findMatchesAsync(Document, String) CompletableFuture
    }
    class DocumentViewerPanel {
        +onNext()
        +onPrevious()
        +onDownload()
    }
    class DocumentViewerController {
        +next() Optional~Match~
        +previous() Optional~Match~
        +statusText() String
    }
    class MatchNavigator {
        +next() Optional~Match~
        +previous() Optional~Match~
        +statusText() String
    }
    class DocumentReaderPanel
    class DocumentExporter {
        <<interface>>
        +export(Document, Path)
    }
    class FileDocumentExporter {
        +export(Document, Path)
    }
    class Document {
        +title() String
        +text() String
        +searchText() String
    }

    MainFrame --> DocumentStore
    MainFrame --> DocumentLibrary
    MainFrame --> DocumentListController
    MainFrame --> DocumentListPanel
    MainFrame --> SearchEngine
    MainFrame ..> SearchTabPanel : opens
    MainFrame ..> DocumentReaderPanel : opens

    DocumentListController --> DocumentLibrary
    DocumentListController --> DocumentListView
    DocumentListPanel ..|> DocumentListView

    SearchTabPanel --> SearchEngine
    SearchTabPanel --> DocumentExporter
    SearchTabPanel ..> DocumentViewerPanel : opens

    DocumentViewerPanel --> DocumentViewerController
    DocumentViewerPanel --> DocumentExporter
    DocumentViewerController --> MatchNavigator
    DocumentViewerController --> Document

    DocumentReaderPanel --> Document
    DocumentReaderPanel --> DocumentExporter
    FileDocumentExporter ..|> DocumentExporter

    DocumentStore --> Document
    DocumentLibrary --> Document
```

---

### 2.2 Use Case 1: Document Import & Persistence

#### Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant Frame as MainFrame
    participant Store as DocumentStore
    participant Lib as DocumentLibrary
    participant Ctrl as DocumentListController

    User->>Frame: clicks File > Import
    Frame->>Frame: showOpenDialog() and input title
    Frame->>Store: containsTitle(title)
    Store-->>Frame: exists (boolean)
    opt exists == true
        Frame->>Frame: showConfirmDialog("Replace document?")
    end
    Note over Frame,Store: importFile runs on the background Executor
    Frame->>Store: importFile(source, title, replace)
    loop for each byte in source
        Store->>Store: validate byte > 0 (plain ASCII)
    end
    alt valid ASCII and save succeeds
        Store->>Store: save(updated) via temp file, swap documents map
        Store-->>Frame: invokeLater(refreshDocuments)
        Frame->>Store: snapshot()
        Store-->>Frame: List of Document
        Frame->>Lib: removeAll(oldDocs) and addAll(snapshot)
        Frame->>Ctrl: refresh()
    else IOException
        Store-->>Frame: invokeLater(showMessageDialog(error))
    end
```

#### Chosen Solution

> **Owner: Omar Hasan** — `DocumentStore`, `DocumentStoreTest`, and import/load wiring in `MainFrame`

- **One document per title:** `DocumentStore` uses a `Map<String, Document>` keyed by title. This makes it easy to check whether a title already exists. If it does, `MainFrame` asks the user before replacing the saved copy.
- **Save the title and text together:** `DocumentStore` checks that the file contains ASCII text and saves a copy of its title and contents. On restart, it reads the saved data and rebuilds the `Document` objects. The imported copy stays the same if the original file is edited, moved, or deleted. One save file makes reloading straightforward, but each import rewrites the collection.
- **Update the app only after saving succeeds:** `DocumentStore` writes the updated collection to a temporary file first. Once that file is moved into place, the store updates its map and `MainFrame` refreshes `DocumentLibrary`. If saving fails, the app shows an error and keeps the previous collection in memory.
- **Keep file work off the Swing thread:** `MainFrame` handles prompts and progress updates, and `DocumentStore` handles file reading and saving on the shared worker pool. After a successful import, the refreshed `DocumentLibrary` supplies the left-hand list and phrase search. This follows MVC and keeps the window responsive during large imports.

#### Alternatives Considered

| Alternative | Why We Did Not Choose It |
| ----------- | ------------------------ |
| Store paths to the original files | Uses less disk space, but editing, moving, or deleting an original would affect what the app can read after import. |
| Write directly to the saved collection | Takes fewer steps, but a failed write could leave the collection incomplete and prevent previously imported documents from reloading. |
| Import on the Swing event dispatch thread | Makes the event handler simpler, but reading and saving a multi-megabyte file could freeze the window. |

---

### 2.3 Use Case 2: Interactive Phrase Search

#### Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant Frame as MainFrame
    participant Lib as DocumentLibrary
    participant Tabs as SearchTabs
    participant Tab as SearchTabPanel
    participant Engine as SearchEngine
    participant Matcher as PhraseMatcher

    User->>Frame: types query and clicks Search
    Frame->>Lib: documents()
    Lib-->>Frame: docs
    Frame->>Tab: new SearchTabPanel(query, docs, engine, ...)
    Frame->>Tabs: openTab(query, tab)
    Frame->>Tab: runSearch()
    Tab->>Engine: searchAsync(query, documents)
    Note over Engine,Matcher: runs on background Executor
    Engine->>Matcher: normalizeQuery(rawQuery)
    Matcher-->>Engine: normalizedQuery
    loop for each doc in snapshot
        Engine->>Matcher: indexOf(doc, normalizedQuery, 0)
        Matcher-->>Engine: firstIndex
        opt firstIndex >= 0
            Engine->>Matcher: count(doc, normalizedQuery)
            Engine->>Matcher: contextBefore / matchedText / contextAfter
            Engine->>Engine: add SearchResult to results
        end
    end
    Engine->>Engine: results.sort(BY_TITLE)
    Engine-->>Tab: invokeLater(showOutcome(outcome))
    Tab->>Tab: populate JComboBox with matching documents
```

#### Chosen Solution

> **Owner: Christopher Perez** — `PhraseMatcher`, `SearchEngine`, `Document`, `AsciiText`, `Match`, `SearchResult`, `SearchOutcome`

- **Whole-phrase, case-insensitive substring match:** The four matching rules together are exactly a case-insensitive search for the query as one contiguous piece of text. `PhraseMatcher.normalizeQuery` trims only leading and trailing whitespace and lowercases ASCII `A`–`Z`; inner spaces are kept exactly. `PhraseMatcher.indexOf` then calls `String.indexOf` on the document's `searchText()`. This handles every rule without special cases: `"computer algorithm"` is found inside `"randomized computer algorithms"`, while `"Computer_Algorithm"`, extra spaces, `"Computing Algorithms"` and `"Computer randomized algorithms"` never contain the exact query characters.
- **Lowercase once at import, not on every search:** `Document` builds `searchText()` once in its constructor with `AsciiText.toLowerAscii`, which changes only `A`–`Z`. The text keeps its exact length, so every `Match(start, end)` found in `searchText()` points to the same characters in `text()`. UC4 highlights rely on this. Java's `toLowerCase()` was avoided because it depends on locale settings and can change a string's length for some non-English characters.
- **Non-overlapping matches:** `findAll` and `count` continue scanning from the end of each match, so `"aa"` in `"aaaa"` counts as 2, not 3. Highlights never overlap, and UC4's **Next** always moves forward to a new match.
- **One result per matching document:** `SearchEngine.match` builds a `SearchResult` holding the match count, the first match, up to 40 characters before and after it (line breaks flattened to spaces for one-line display) and the matched text in its original casing. `SearchOutcome` collects the results sorted by `BY_TITLE` (case-insensitive, ties broken by exact title), along with the normalized query, the number of documents searched and the elapsed time.
- **Off the Swing thread, cancellable:** `searchAsync` copies the document list (`List.copyOf`) so later imports or deletions cannot change it mid-scan. It then runs the scan on the shared executor and returns a `CompletableFuture`. The scan checks `future.isCancelled()` between documents and stops early if the future is cancelled. `SearchTabPanel` returns to the EDT with `SwingUtilities.invokeLater`, so `SearchEngine` never touches Swing.
- **Testable without a GUI:** The synchronous static methods `search(...)` and `findMatches(...)` hold all the logic, and the async methods only move it onto the executor. `PhraseMatcherTest` asserts every example from the UC2 requirements. `SearchEngineTest.searchesSeveralMegabytesQuickly` enforces the `< 1000 ms` target on a ~20 MB corpus.

#### Alternatives Considered

| Alternative | Why We Did Not Choose It |
| ----------- | ------------------------ |
| Inverted index (word → documents) | Faster for very large collections, but it stores whole words. Matching `"algorithm"` inside `"algorithms"` and checking exact spacing would need a second scan of the text anyway. The index would also have to be updated on every import and delete. A direct scan already meets the `< 1000 ms` target for ~20 MB. |
| Regular expressions (`Pattern.quote` + `CASE_INSENSITIVE`) | Every query must be escaped (e.g. `C++` breaks an unescaped pattern), and regex matching is slower than `String.indexOf` for plain text. Its case folding also applies to non-ASCII characters, which our ASCII-only rules do not need. |
| Lowercase the text on every search (`text.toLowerCase()`) | Repeats megabytes of copying on every search of every document. It is also locale-dependent and can change string length, which would break UC4 highlight positions. |
| `String.regionMatches(true, ...)` at every position | Avoids storing a lowercased copy, but compares character by character in plain Java at every position. `String.indexOf` is heavily optimized inside the JVM, and the lowercased copy only costs memory equal to the text's length. |
| Suffix array or suffix tree | Very fast substring lookups, but it uses several times the document's size in memory and is slow to build on import. That is too much overhead for documents of a few megabytes. |
| Count overlapping matches | `"aa"` in `"aaaa"` would give 3 matches. Highlights would stack on top of each other, and **Next** would move by a single character. |
| Search documents in parallel (`parallelStream`) | It would use the shared common thread pool beside our 2-thread executor and compete with imports and downloads. A single worker already meets the performance target. |

---

### 2.4 Use Case 3: Document List, Deletion & Direct Reading

#### Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant View as DocumentListView (DocumentListPanel)
    participant Table as DocumentTableModel
    participant Ctrl as DocumentListController
    participant Lib as DocumentLibrary
    participant Frame as MainFrame

    Note over User,Lib: Bulk Deletion (Controller talks only to DocumentListView interface)
    User->>View: checks boxes and clicks "Delete selected"
    View->>Ctrl: requestDelete()
    Ctrl->>View: checkedDocuments()
    View->>Table: checkedDocuments()
    loop for each row in table
        opt checked.get(row) == true
            Table->>Table: add documents.get(row) to selected
        end
    end
    Table-->>View: selected
    View-->>Ctrl: selected
    Ctrl->>View: showDeleteConfirmation(selected, confirmedAction)
    alt selected is empty
        View->>User: show "Select at least one document."
    else user confirms YES in scrollable dialog
        View->>Ctrl: confirmedAction.run()
        Ctrl->>Lib: removeAll(selected)
        Ctrl->>Ctrl: refresh()
        Ctrl->>Lib: documents()
        Lib-->>Ctrl: sortedDocs
        Ctrl->>View: setDocuments(sortedDocs)
        View->>Table: setDocuments(sortedDocs)
    end

    Note over User,Frame: Direct Reading
    User->>View: double-clicks row
    View->>Table: documentAt(row)
    Table-->>View: doc
    View->>Frame: openDocumentTab(doc)
```

#### Chosen Solution

> **Owner: Brian Brown** - 'DocumentListView','DocumentListPanel', 'DocumentTableModel', 'DocumentListController', 'DocumentLibrary'

- **Table of documents, ordered by title:** DocumentLibrary keeps all the documents imported into the system contained in a single library, with a comparator to keep the table ordered by title, and provides the ability to remove documents that have been checked for removal. These calls come from the DocumentListPanel, which then calls the DocumentListController, and it calls the DocumentLibrary. This removes the responsibility of document management from the view/swing components, adhering to encapsulation and to the MVC design framework. 
- **Title, preview, deletion box table:** DocumentListPanel implements the DocumentListView interface and handles the creation and displaying of the JTable used for storing the documents. It handles the displaying of all important UI elements, including the 3 column table. The DocumentTableModel class (which extends AbstractTableModel) supplies the columns for the table and handles the backend information for the table itself, including formatting document previews to the ~500 character limit. This also means that the duties of displaying the table and handling the table's information are separated, adhering to the Single Responsibility principle. 
- **Check documents for deletion and confirm with button:** DocumentListPanel allows for the ticking of checkboxes for each document, adding it to a list of marked documents for deletion. Upon a deletion request, the panel creates a popup that lets the user confirm or cancel their delete request, which if confirmed goes through to the controller, and then to the library where the deletion occurs. This adheres to the MVC framework, and more importantly, prevents the document management logic from being handled by swing and view classes.
- **Other notable or important elements:** The popup deletion dialogue includes the titles of the documents being deleted, the DocumentListPanel is able to be resized, and elipses are added at the end of previews.
- **No GUI required for testing:** Due to the creation of a FakeDocumentListView class in the DocumentListControllerTest class, it can be tested without the need for a GUI. The other classes have no need for this creation of a tester class and can be tested on their own. 
#### Alternatives Considered


| Alternative | Why We Did Not Choose It |
| ----------- | ------------------------ |
| DefaultListModel<Document> instead of DocumentLibrary, which could store the documents directly. | This would couple document collection to Swing, and makes the model harder to test without the use of Swing. It's also less reusable outside the user interface we created. |
| Document list in MainFrame rather than use of DocumentLibrary | It's fine on smaller applications, but makes the frame responsible for handling data violating SRP, in addition to making it harder to test and harder to reuse. |
| Deletion logic within DocumentListPanel itself | Also violates SRP by making view responsible for document management logic, and requires DocumentListPanel to know about DocumentLibrary. Increases coupling to an unnecessary degree. |
| Using an event-listener interface instead of runnable for document deletion | Runnable is simpler, and prevents view from potentially being responsible for getting deletion selecitons. |
| Utilizing just DocumentListPanel instead of implementing DocumentListView | Makes things simple, but also means the controller becomes coupled to Swing and prevents the controller from being easily tested with a fake view. Using DocumentListView allows for more flexibility in the future. |
| Using JList<Document> for the DocumentListPanel | Is simpler than a JTable, but creating the preview and checkbox columns need more work, and requires additional synch between title list, preview list and deletion mechanics. |
| DefaultTableModel instead of DocumentTableModel | Quick, in swing, adds and removes rows easily. However, uses Object values which are untyped, and could result in Document identity being lost unless it's stored separately. It also means that runtime casting errors are easier to cause, and logic can get mixed up. |
| JavaFX TableView over DocumentTableModel | Provides stronger support for collections and more flexible rendering and cell creation, but would create bigger migration effort and is more complicated than is necessary. |

---

### 2.5 Use Case 4: Read a Document with Highlights

#### Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant Tab as SearchTabPanel
    participant Latest as LatestRequest
    participant Engine as SearchEngine
    participant Matcher as PhraseMatcher
    participant Ctrl as DocumentViewerController
    participant Nav as MatchNavigator
    participant Viewer as DocumentViewerPanel
    participant Frame as MainFrame

    User->>Tab: selects doc in dropdown
    Tab->>Latest: begin()
    Latest-->>Tab: ticket
    Tab->>Engine: findMatchesAsync(doc, query)
    Note over Engine,Matcher: runs on background Executor
    Engine->>Matcher: findAll(doc, normalizedQuery)
    Matcher-->>Engine: matches
    Engine-->>Tab: invokeLater(showViewer(ticket, doc, matches))
    Tab->>Latest: isCurrent(ticket)
    Latest-->>Tab: current (boolean)
    alt current == true
        Tab->>Ctrl: new DocumentViewerController(doc, matches)
        Ctrl->>Nav: new MatchNavigator(matches)
        Tab->>Viewer: new DocumentViewerPanel(ctrl, executor, exporter)
        Tab->>Frame: openSearchTab(query, viewer)
    else current == false
        Tab->>Tab: discard stale result
    end

    User->>Viewer: clicks Next
    Viewer->>Ctrl: next()
    Ctrl->>Nav: next()
    Nav-->>Ctrl: Optional of Match
    Ctrl-->>Viewer: Optional of Match
    Viewer->>Viewer: showCurrent()
```

#### Chosen Solution

- **Read-only text area with highlights:** `DocumentViewerPanel` shows `document.text()` in a read-only `JTextArea` with Swing's `DefaultHighlighter`. Every match is painted yellow once when the viewer opens, and only one orange highlight moves when clicking **Previous** or **Next**.
- **Shared character positions:** `Document` keeps a lowercased copy (`searchText()`) with the same length as `text()`, so match positions found in UC2 highlight the exact right characters in the original text.
- **Separated navigation logic:** `DocumentViewerController` checks that every match range fits within `document.length()` and delegates circular navigation (`Previous` and `Next` wrapping around the ends) to `MatchNavigator`. Neither class touches Swing, making them easy to unit test.
- **Ignoring outdated selections:** Each `SearchTabPanel` owns a `LatestRequest` counter. If the user picks Document A and then immediately picks Document B, Document A's late result is dropped when `isCurrent(ticket)` returns `false`.

#### Alternatives Considered

| Alternative                                             | Why We Did Not Choose It                                                                                                |
| ------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- |
| Render matches as HTML in a `JEditorPane`               | Requires escaping the entire document into HTML, renders slowly on large files, and forces remapping character offsets. |
| Re-run the phrase search inside `DocumentViewerPanel`   | Duplicates UC2's matching code and mixes search logic into the viewer.                                                  |
| Share one `LatestRequest` across `MainFrame`            | Picking a document in one search tab would cancel an in-flight pick in another tab.                                     |
| Scroll-only reading without `Previous` / `Next` buttons | Does not satisfy UC4; users cannot step through matches in a long document.                                             |

---

### 2.6 Use Case 5: Download a Document

#### Sequence Diagram

```mermaid

sequenceDiagram
    actor User
    participant Panel as DocumentViewerPanel
    participant Chooser as JFileChooser
    participant Worker as Executor
    participant Exporter as DocumentExporter

    User->>Panel: Click Download
    Panel->>Chooser: showSaveDialog()
    Chooser-->>Panel: Chosen target
    Panel->>Worker: Submit existence check
    Worker->>Worker: Files.exists(target)
    Worker-->>Panel: Result via invokeLater
    opt Target exists
        Panel->>User: Confirm replacement
    end
    Panel->>Worker: Submit save
    Worker->>Exporter: export(document, target)
    Exporter->>Exporter: Encode ASCII, write temp file, move
    alt Save succeeds
        Worker-->>Panel: Completion via invokeLater
        Panel-->>User: Show saved message
    else Save fails
        Worker-->>Panel: Error via invokeLater
        Panel-->>User: Show error dialog
    end
```

#### Chosen Solution

- Export through DocumentExporter: DocumentViewerPanel uses the interface; DocumentReaderPanel passes its exporter to the shared viewer. Tests can supply a fake exporter.
- Validate ASCII before writing: FileDocumentExporter rejects non-ASCII text with an IOException before creating a file.
- Protect the destination: The exporter writes a temporary file in the target folder and moves it into place. It uses an atomic move when supported.
- Keep file work off the UI thread: The destination check and export run on an executor; Swing shows the overwrite prompt and result.
- MVC keeps file logic out of the view. The interface supports low coupling and interchangeable exporters (DIP/Strategy), while the immutable stored text supplies the download. Background work keeps the GUI responsive for large files.

#### Alternatives Considered

| Alternative                                       | Why We Did Not Choose It                                                                                |
| ------------------------------------------------- | ------------------------------------------------------------------------------------------------------- |
| Write directly to the destination                 | A failed write could leave a partial file or damage an existing copy. |
| Copy the original imported file from disk         | We store document text, not file paths, and the original file may have moved or been deleted.           |
| Run the file check or save on the Swing UI thread | Writing a multi-megabyte file would freeze the window.                                                  |

---

## 3. Implementation

### 3.1 Major Class Skeletons

```java
// models/Document.java — Immutable document with pre-lowercased searchText
public final class Document {
    public Document(String title, String text);
    public String title();
    public String text();
    public String searchText(); // same length as text(), ASCII A-Z lowercased
    public int length();
}

// models/DocumentLibrary.java — Title-sorted list model for UC3
public final class DocumentLibrary {
    public void add(Document document);
    public void addAll(Collection<Document> documents);
    public List<Document> documents();
    public void removeAll(Collection<Document> documentsToRemove);
    public int size();
}

// controllers/DocumentStore.java — Saves and loads imported documents on disk
public final class DocumentStore {
    public DocumentStore(File saveFile);
    public boolean containsTitle(String title);
    public List<Document> snapshot();
    public synchronized void load() throws IOException;
    public synchronized void importFile(File source, String title, boolean replace) throws IOException;
}

// controllers/SearchEngine.java — Runs phrase search and match lookup
public final class SearchEngine {
    public SearchEngine(Executor executor);
    public CompletableFuture<SearchOutcome> searchAsync(String rawQuery, Collection<Document> documents);
    public CompletableFuture<List<Match>> findMatchesAsync(Document doc, String rawQuery);
    public static SearchOutcome search(String rawQuery, Collection<Document> documents, BooleanSupplier cancelled);
    public static List<Match> findMatches(Document doc, String rawQuery);
}

// controllers/DocumentListController.java — Coordinates DocumentLibrary and DocumentListView
public final class DocumentListController {
    public DocumentListController(DocumentLibrary library, DocumentListView view);
    public void refresh();
}

// controllers/DocumentViewerController.java — Holds viewer document and match navigation
public final class DocumentViewerController {
    public DocumentViewerController(Document document, List<Match> matches);
    public List<Match> matches();
    public Optional<Match> current();
    public Optional<Match> next();
    public Optional<Match> previous();
    public String statusText();
}

// controllers/DocumentExporter.java — Single-method interface for exporting files
@FunctionalInterface
public interface DocumentExporter {
    void export(Document document, Path destination) throws IOException;
}

// views/MainFrame.java — Single main window wiring UC1-UC5 together
public final class MainFrame extends JFrame {
    public MainFrame(ExecutorService executor);
    public void openSearchTab(String searchTerm, JComponent content);
    public void openDocumentTab(Document document);
}
```

### 3.2 Tricky Pieces & Code Coupling

If another CS 151 team reads our code, these are the main parts to watch out for:

1. **Shared Thread Pool (`LocalSearchEngine` and `MainFrame`):** `LocalSearchEngine.main` creates one 2-thread `ExecutorService` and hands it to `MainFrame`, which shuts it down when the window closes. All disk I/O and searching run on those worker threads, and every UI update returns to Swing through `SwingUtilities.invokeLater`.
2. **Two Document Holders in `MainFrame` (`DocumentStore` vs. `DocumentLibrary`):** `DocumentStore` handles saving and loading `~/.local-search-engine.ser`, while `DocumentLibrary` feeds the sorted left-hand table. After startup load or an import, `MainFrame.refreshDocuments()` copies `store.snapshot()` into `library`. Right now, `DocumentListController` only deletes from `DocumentLibrary` in memory, so deleted files vanish during the session but return if you restart or import again.
3. **Dropdown Refills and Fast Clicks (`SearchTabPanel` and `LatestRequest`):** Adding items to a Swing `JComboBox` fires its click listener automatically, so `SearchTabPanel` sets a `populating` flag while loading results so the first document does not open on its own. When the user clicks between documents quickly, `LatestRequest` tracks the newest click with a counter so a slower earlier click does not open its tab afterward.
4. **Keeping Highlight Positions Exact (`Document` and `AsciiText`):** `Document` builds a lowercased copy (`searchText()`) by converting only ASCII `A`–`Z` one-for-one. Because the length never changes, every `Match(start, end)` found during search highlights the exact same characters in the original text.
5. **Headless Unit Tests (73 JUnit 5 Tests):** To test without opening windows (`-Djava.awt.headless=true`), our tests swap in fake implementations of `DocumentListView` and `DocumentExporter` and call the view methods directly instead of simulating mouse clicks.

---

## 4. Timeline and Responsibility

### 4.1 Team Work Distribution

| Team Member           | Primary Responsibility                                         | Key Classes & Tests                                                                                                                                                                                                                                    |
| --------------------- | -------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| **Omar Hasan**        | Use Case 1: Document Import & Persistence                      | `DocumentStore`, `DocumentStoreTest`, initial `MainFrame` import/load wiring                                                                                                                                                                           |
| **Christopher Perez** | Use Case 2: Phrase Search & Search Tabs                        | `SearchEngine`, `PhraseMatcher`, `Document`, `AsciiText`, `Match`, `SearchResult`, `SearchOutcome`, `SearchTabs`, `SearchEngineTest`, `PhraseMatcherTest`, `AsciiTextTest`, `SearchTabsTest`                                                           |
| **Brian Brown**       | Use Case 3: Document List, Deletion & Initial Design Doc       | `DocumentLibrary`, `DocumentListController`, `DocumentListView`, `DocumentListPanel`, `DocumentTableModel`, `DocumentLibraryTest`, `DocumentListControllerTest`, `DocumentTableModelTest`, initial design document draft                               |
| **Anurag Vatash**     | Use Case 4: Highlighted Viewer, Match Navigation & Integration | `DocumentViewerController`, `MatchNavigator`, `LatestRequest`, `DocumentViewerPanel`, `SearchTabPanel`, `DocumentViewerControllerTest`, `MatchNavigatorTest`, `LatestRequestTest`, `DocumentViewerPanelTest`, `SearchTabPanelTest`, `MainFrame` wiring |
| **Abhinav Vatash**    | Use Case 5: Document Export & Read-Only Reader                 | `DocumentExporter`, `FileDocumentExporter`, `DocumentReaderPanel`, `FileDocumentExporterTest`, `DocumentReaderPanelTest`                                                                                                                               |

### 4.2 Major Milestones

| Date            | Milestone / Deliverable                                                                     | Owner(s)                       |
| --------------- | ------------------------------------------------------------------------------------------- | ------------------------------ |
| Nov 9, 2026     | Requirement revision: single `MainFrame`, split pane, closable search tabs, non-blocking UI | Full Team                      |
| Nov 26–27, 2026 | Initial Design Document draft                                                               | Brian Brown                    |
| Nov 28, 2026    | Design Document update; Use Case 2 (Phrase Search)                                          | Brian Brown, Christopher Perez |
| Nov 29, 2026    | Use Case 4 (Highlighted Viewer) & Use Case 5 (Document Download)                            | Anurag Vatash, Abhinav Vatash  |
| Dec 1, 2026     | Use Case 1 (Document Import & Persistence)                                                  | Omar Hasan                     |
| Dec 4, 2026     | Use Case 3 (Document List & Deletion)                                                       | Brian Brown                    |
| Dec 5–6, 2026   | Integration on `main` (`MainFrame` wiring, `pom.xml` fix, 73 headless tests passing)        | Full Team                      |
| Dec 7, 2026     | Final Design Document review & Presentation                                                 | Full Team                      |

---

## 5. Adjustments

### 5.1 Nov 9 Requirement Changes

- **One Main Window Plus Dialogs:** Everything stays in one `MainFrame` split into a left document list and right-side tabs instead of opening separate windows. Modal dialogs (`JFileChooser`, `JOptionPane`) are allowed for user prompts as long as file work runs off the UI thread.
- **Closable Search Tabs:** Each search opens its own closable tab named after the search term (`SearchTabs`), unblocking the UI immediately for new queries.
- **Dropdown Inside Search Tabs:** Each `SearchTabPanel` displays a dropdown at the top listing matching documents sorted by title; picking a document opens its highlighted viewer tab.

### 5.2 Adjustments During Implementation

- **Consistent ASCII Enforcement:** Both `DocumentStore.importFile` and `FileDocumentExporter` reject non-ASCII bytes with an error message so import and export follow the same rule.
- **Shared Export Contract:** Both `DocumentViewerPanel` (opened from a search tab) and `DocumentReaderPanel` (opened by double-clicking the document list) share `DocumentExporter` / `FileDocumentExporter`.
- **Maven Entry Point Fix:** Updated `pom.xml` `<mainClass>` from `app.LocalSearchEngine` to `views.LocalSearchEngine` to match our MVC package structure.
- **Remaining Limitations to Address Later:**
  - `SearchEngine` checks cancellation between documents, but closing a tab in `SearchTabs` does not yet cancel an active search future.
  - UC3 deletions remove documents from `DocumentLibrary` in memory; persisting deletions to `~/.local-search-engine.ser` requires adding a delete method to `DocumentStore`.
  - `DocumentReaderPanel` and `DocumentViewerPanel` remain separate panels sharing `DocumentExporter`, though they could be unified into one viewer panel with an empty match list.

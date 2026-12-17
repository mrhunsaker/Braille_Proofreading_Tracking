# Implementation reference

The application is implemented in one main Java Swing source file: `src/main/java/org/example/braille/Braille_Tactile_Checklist_App_Full.java`. Maven targets Java 21 and packages the application with its runtime dependencies.

## Application lifecycle and UI composition

- `main()` starts the desktop application.
- `createAndShowGUI()` assembles the main window and its controls.
- `buildTopPanel()` creates project metadata controls.
- `buildChecklistPanel()` creates the checklist table.
- `buildBottomPanel()` creates the notes and action area.
- `applyGlobalFont()`, `applyAccessibleColorScheme()`, and `applyTheme()` manage presentation and accessibility-oriented display settings.
- A custom focus-traversal policy controls keyboard movement through the interface.

## Project and volume workflow

The code models a hierarchy of projects and volumes. The main data actions are:

| Method | Responsibility |
|---|---|
| `onNewProject()` | Create a project record and initialize its metadata. |
| `onLoadProject()` | Select and load an existing project. |
| `onAddVolume()` | Add or ensure a volume under the current project. |
| `onSaveResponses()` | Persist the current checklist responses. |
| `loadResponsesForCurrentVolume()` | Restore saved responses for the selected volume. |
| `onLoadLatestProject()` | Restore the most recently used project. |
| `onClear()` | Clear the current form state. |

The database is SQLite and foreign-key enforcement is enabled. SQL statements use prepared statements. The database is created/initialized by `ensureDatabaseAndLoadItems()`; checklist items are populated when needed and then loaded for display.

## Checklist model

Checklist rows can represent headings or answerable items. An answerable item tracks its item ID, displayed text, selection state (acceptable/unacceptable), and per-item note. The table model exposes these values to Swing's table UI and editor/renderer components.

The checklist is intended to be data-driven: item definitions are stored in the database and responses are associated with a project volume. When changing checklist definitions or schema behavior, review the initialization/migration logic and back up the SQLite database first.

## Notes and PDF output

- `updateConcatenatedNotes()` rebuilds the aggregate notes text from item-level notes.
- `onExportNotesToPdf()` exports the notes record.
- `downloadPdfChecklist()` provides the checklist PDF resource/export workflow.
- The repository includes a PDF checklist resource under `src/main/resources/pdf/`.

The aggregate notes view is derived from the item-level note fields; it should not be treated as an independent source of truth.

## Accessibility implementation

The source includes global font settings, an accessible color scheme, custom focus traversal, keyboard-operable actions, row-height recalculation, and an `announce()` helper for status feedback. Review these mechanisms when adding controls: every new interactive element should have a meaningful accessible name, predictable focus order, and status feedback that does not depend only on color or visual position.

## Developer workflow

```bash
mvn test
mvn package
```

The Maven project declares Java 21. Run the packaged shaded JAR from `target/`; use the generated filename rather than hard-coding a version string. The application stores its SQLite database in the current working directory as `checklist.db`, so launch from a known writable data directory and back up the database before upgrading.

[Main source file](https://github.com/mrhunsaker/Braille_Proofreading_Tracking/blob/main/src/main/java/org/example/braille/Braille_Tactile_Checklist_App_Full.java) · [Maven configuration](https://github.com/mrhunsaker/Braille_Proofreading_Tracking/blob/main/pom.xml)
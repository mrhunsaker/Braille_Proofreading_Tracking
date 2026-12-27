<!--
Copyright 2025 The ProofreadingTrack Authors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
-->

Braille Tactile Checklist App
=================================

Overview
--------

This Swing-based Java application helps you proofread embossed Braille documents with tactile graphics. It organizes proofreading work into Projects and Volumes, guides you through a structured checklist, and stores responses in an embedded SQLite database (`checklist.db`). The app emphasizes accessibility (focus traversal, readable fonts/themes) and provides an “Export Notes to PDF” feature for simple reporting.

Key Features
------------

- Organized workflow
  - Projects → Volumes → Checklist items
  - Per-item Acceptable/Unacceptable status, with per-item notes
- Built-in checklist
  - Pre-populated, sectioned checklist suitable for embossed Braille with tactile graphics
  - Readable table with wrapped descriptions and accessible navigation
- Notes management
  - Per-item notes are automatically aggregated in the bottom “Notes” field
  - Multiline format for clarity:
    - Line 1: Item X. [Item label text]
    - Line 2: [Your per-item note]
    - Line 3: blank line
- Export Notes to PDF
  - Title “Proofreading Checklist Report” at the top in 14 pt
  - Project, Date, Transcriber, Proofreader lines (12 pt), then a blank line
  - Notes content printed as plain text with word wrapping
  - US Letter page size, 1-inch margins
  - Uses JetBrains Mono when bundled; falls back to Helvetica if unavailable
- Accessibility and look & feel
  - Global, readable UI font (16 pt) with FlatLaf themes available
  - Custom focus traversal to move logically through inputs, table, and bottom controls

How It Works
------------

- Data model:
  - Projects: Title (unique), Transcriber, Proofreader, Total Volumes (optional)
  - Volumes: Belong to a Project; each has a Volume Number and saved Notes
  - Checklist Items: Pre-populated and grouped by section, ordered for display
  - Responses: For each Volume and Item, store status (Acceptable/Unacceptable) and per-item note
- UI flow:
  1. Create or load a Project
  2. Use Add / Ensure Volume after entering a volume number. Save any changes before switching volumes or projects.
     A different new volume starts with a blank checklist. Selecting an existing volume restores its saved responses.
     After switching projects, select a volume again.
  3. Complete the checklist: mark status and add per-item notes
  4. Save responses (persists to SQLite)
  5. Export Notes to PDF if desired
- Notes aggregation:
  - The bottom “Notes” box is automatically rebuilt from per-item notes and is not mixed with manual free text
  - Format for each note:
    - `Item X. [Item label text]`
    - `[Your per-item note]`
    - blank line

Build
-----

This project uses Maven and targets Java 21.

- Build the fat (shaded) JAR (same command regardless of shell):

```bash
mvn -DskipTests package
```

- The shaded JAR will be created under `target/` with a name like `braille-tactile-checklist-app-0.1.0-shaded.jar`.

Run
---

- Run the application with:

```bash
java -jar target/braille-tactile-checklist-app-0.1.0-shaded.jar
```

Generate Javadocs
-----------------

The Maven build is configured to generate and attach Javadocs. You can:

- Build Javadoc HTML (as part of the site phase):

```bash
mvn site
```

- Or generate a Javadoc JAR as an artifact:

```bash
mvn package
```

Outputs:
- HTML docs: `target/site/apidocs/`
- Javadoc JAR: `target/braille-tactile-checklist-app-*-javadoc.jar`

Database & Migration
--------------------

The application stores data in `checklist.db` in the current working directory. On first run the app will create the necessary tables.

Migration notes:
- If the app detects an older `checklist_items` schema, it will:
  1) Rename the existing `checklist_items` table to a timestamped backup
  2) Recreate `checklist_items` with `(item_id, description, section_title, pos)`
  3) Repopulate the table from the built-in `SECTIONS` definition

Recommendation: If you have important data, back up `checklist.db` before running the app to preserve any custom entries.

Contributing
------------

Contributions are welcome! Typical workflow:
1. Fork the repository and create a feature branch
2. Make your changes with clear commit messages
3. Ensure the app builds and runs locally (`mvn -DskipTests package`)
4. Add/update Javadocs where appropriate
5. Open a Pull Request describing the change, rationale, and testing performed

Please keep changes focused. For larger changes, consider opening an issue first to discuss direction and design.

Reporting Issues
----------------

Open an issue on this project’s GitHub repository (Issues tab) and include:
- Summary of the problem and expected behavior
- Steps to reproduce
- Screenshots or logs if helpful (console output, stack traces)
- Environment details: OS, Java version, how you launched the app, etc.

License
-------

This project is licensed under the Apache License, Version 2.0. See the `LICENSE` file for details.

Credits
-------

- SQLite JDBC driver: `org.xerial:sqlite-jdbc`
- Look & Feel: `com.formdev:flatlaf` and `flatlaf-intellij-themes`
- PDF generation: `org.apache.pdfbox:pdfbox`
- JetBrains Mono font for UI and export (when available)

Notes
-----

- The application's main class is `org.example.braille.Braille_Tactile_Checklist_App_Full` and the Maven POM is configured to include it in the shaded JAR manifest.
- Tested with Java 21 and `org.xerial:sqlite-jdbc:3.41.2.1`.


Automated build validation
--------------------------

The `.github/workflows/maven.yml` workflow builds the Java 21 application on pushes and pull requests to `main`. It runs Maven's `package` and `test` lifecycle phases. The current repository does not yet contain a dedicated `src/test` JUnit suite, so this is currently a compile/package gate rather than behavioral regression coverage. Add isolated tests for database operations, checklist state, and PDF export as those components are stabilized.

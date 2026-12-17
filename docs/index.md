# Braille Tactile Checklist App

A desktop application for documenting the proofreading of embossed Braille materials, including documents containing tactile graphics.

**Primary tasks:** organize proofreading by project and volume, complete a structured checklist, record item-level notes, and export a notes report as PDF.

[Source code and releases](https://github.com/mrhunsaker/Braille_Proofreading_Tracking) · [Report a problem](https://github.com/mrhunsaker/Braille_Proofreading_Tracking/issues)

## Workflow

1. Create a project and enter its title, transcriber, proofreader, and (optionally) expected volume count.
2. Create or select a volume belonging to that project.
3. Work through the built-in checklist. Each item can be marked **Acceptable** or **Unacceptable** and can have an explanatory note.
4. Save the responses. Project, volume, checklist responses, and notes are persisted in the local SQLite database.
5. Export the accumulated notes to PDF when a review record is needed.

The checklist is grouped into sections and presented in a table. The application provides a larger global font and a custom focus traversal order to make keyboard operation more predictable.

## Notes and PDF reports

Each item's note is automatically incorporated into the aggregate Notes area. The generated text identifies the checklist item and its label, followed by the note. The aggregate is rebuilt from the item-level notes; it is not a separate free-form notes field.

The PDF report includes a report title and project metadata (project, date, transcriber, and proofreader), followed by the notes. It uses US Letter paper with one-inch margins. JetBrains Mono is used when available; otherwise the application falls back to Helvetica.

## Build and run

The application uses Maven and targets **Java 21**.

```bash
mvn -DskipTests package
java -jar target/*-shaded.jar
```

The shaded JAR is produced under `target/`; inspect that directory and run the generated shaded JAR rather than hard-coding a versioned filename.

## Data storage and migration

The application stores its SQLite database in `checklist.db` in the current working directory. The database is initialized on first run. When an older checklist-item schema is detected, the application backs up the old table under a timestamped name, recreates the current table structure, and repopulates the built-in checklist.

**Back up `checklist.db` before upgrading or running a new build against important data.** The schema migration is designed around the built-in checklist; do not assume custom checklist-item rows will be preserved.

## Developer documentation

Generate the Maven site and Javadocs with:

```bash
mvn site
```

The HTML API documentation is written to `target/site/apidocs/`. The project also attaches a Javadoc JAR during packaging.

For bug reports, include the operating system, Java version, launch command, steps to reproduce, and any console output or stack trace. See the [repository README](https://github.com/mrhunsaker/Braille_Proofreading_Tracking/blob/main/README.md) and [Apache License 2.0](https://github.com/mrhunsaker/Braille_Proofreading_Tracking/blob/main/LICENSE).## Developer reference

- [Implementation reference](implementation-reference.md) — application structure, project/volume operations, checklist model, PDF export, and accessibility implementation.

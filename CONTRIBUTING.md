# Contributing to ProofreadingTrack

Thank you for your interest in contributing! This document describes how to propose changes, the coding and documentation standards we follow, and how to submit a high-quality pull request.

The project is licensed under the Apache License, Version 2.0. By contributing, you agree that your contributions will be licensed under the same terms.

---

## Table of Contents

- [Project Setup](#project-setup)
- [How to Contribute](#how-to-contribute)
- [Pull Request Checklist](#pull-request-checklist)
- [Coding Style and Guidelines](#coding-style-and-guidelines)
- [Accessibility Expectations](#accessibility-expectations)
- [Database and Migrations](#database-and-migrations)
- [Javadocs and Documentation](#javadocs-and-documentation)
- [License Headers](#license-headers)
- [Commit Messages](#commit-messages)
- [Issue Reports and Feature Requests](#issue-reports-and-feature-requests)
- [Security](#security)
- [Code of Conduct](#code-of-conduct)
- [Questions](#questions)

---

## Project Setup

- Java: 21
- Build tool: Maven (3.9+ recommended)
- UI: Swing with FlatLaf (and optional theme pack)
- DB: SQLite (embedded via `org.xerial:sqlite-jdbc`)
- PDF: PDFBox (for exporting Notes to PDF)
- Font: JetBrains Mono (bundled and used in UI and PDF when available)

Build and run:
```bash
# Build the shaded jar
mvn -DskipTests package

# Run
java -jar target/braille-tactile-checklist-app-0.1.0-shaded.jar
```

Generate Javadocs:
```bash
# HTML docs at target/site/apidocs/
mvn site

# Javadoc jar artifact (attached during package)
mvn package
```

License headers (ensure all files carry headers):
```bash
# Check headers (validate phase also executes this)
mvn validate

# Automatically add/update headers
mvn process-sources
```

---

## How to Contribute

1. Fork the repo and clone your fork.
2. Create a feature branch off `main`:
   ```bash
   git checkout -b feature/short-description
   ```
3. Implement your change:
   - Keep PRs focused and reasonably small
   - Follow the style and Javadoc guidelines below
   - Include appropriate tests or describe manual test steps
4. Ensure it builds and Javadocs pass with strict doclint:
   ```bash
   mvn clean verify
   mvn site
   ```
5. Update docs (README, Javadocs) when user-facing behavior changes.
6. Push and open a Pull Request (PR) against `main`.

Tip: If you plan a large change, open an issue first to discuss scope and design before coding.

---

## Pull Request Checklist

- [ ] Code compiles and tests pass: `mvn clean verify`
- [ ] Javadocs build cleanly with strict doclint: `mvn site`
- [ ] License headers present on all new/modified files: `mvn process-sources`
- [ ] No unrelated changes or reformat-only diffs
- [ ] README and/or in-app strings updated, if behavior changed
- [ ] Commit messages are clear (see [Commit Messages](#commit-messages))
- [ ] Manual testing notes included in the PR description (steps + environment)
- [ ] Accessibility maintained or improved (see [Accessibility Expectations](#accessibility-expectations))

---

## Coding Style and Guidelines

- General Java conventions:
  - Use clear, self-documenting names
  - 4-space indentation, no tabs
  - Keep lines ~120 chars or fewer (wrap where sensible)
  - Avoid “magic numbers”; prefer named constants
  - Favor immutability and final fields where appropriate
  - Use try-with-resources for JDBC/streams
  - Always use prepared statements for database operations
  - Enable SQLite foreign keys (the app does this globally)
- UI structure:
  - Keep UI logic and persistence separate where possible
  - Update the status label with concise, actionable messages
  - Maintain consistent component accessible names/descriptions
- Error handling:
  - Show user-friendly messages with `JOptionPane`
  - Log stack traces to console for debugging
  - Fail fast on invalid inputs (with clear errors)

---

## Accessibility Expectations

This application emphasizes accessible workflows. When changing UI:
- Ensure every interactive control has a meaningful accessible name and description.
- Respect the custom focus traversal order; update it if adding new focusable components.
- Avoid color-only signals; rely on labels, structure, and standard component states.
- Keep default UI font readable (the app globally uses 16 pt).
- Maintain keyboard accessibility (e.g., bindings, TAB traversal).

---

## Database and Migrations

- Schema lives in SQLite (`checklist.db`) in the working directory.
- Migrations:
  - If you change schema, design the migration to be safe and idempotent.
  - Always back up the original table(s) before structural changes (rename/clone).
  - Populate seed data deterministically and preserve ordering.
- Use prepared statements for all queries and updates.
- Keep foreign key support enabled (`PRAGMA foreign_keys = ON`).

---

## Javadocs and Documentation

Javadocs are built with strict doclint and treated as part of the CI quality bar:
- Every public method/class should have Javadoc with appropriate tags:
  - `@param`, `@return`, `@throws`, etc.
- Include high-level class Javadocs describing responsibilities and usage.
- Private methods in core flows (UI builders, actions, persistence, helpers) should be documented to clarify behavior and invariants.
- Keep README current with visible user-facing changes.

Commands:
```bash
# Build Javadocs (strict mode enabled in this project)
mvn site

# Build (attaches javadoc jar)
mvn package
```

---

## License Headers

All files must include the Apache 2.0 license header at the top.

Java (block comment):
```java
/*
Copyright 2025 The ProofreadingTrack Authors

Licensed under the Apache License, Version 2.0 (the "License");
...
*/
```

XML/Markdown (XML-style comment at top):
```xml
<!--
Copyright 2025 The ProofreadingTrack Authors

Licensed under the Apache License, Version 2.0 (the "License");
...
-->
```

Automate and verify:
```bash
# Check headers
mvn validate

# Add/update headers automatically
mvn process-sources
```

---

## Commit Messages

We recommend using Conventional Commits (not strictly enforced, but helpful):
- `feat(component): short summary`
- `fix(db): handle null volume notes`
- `docs(readme): add build instructions`
- `refactor(ui): extract panel builder`
- `test: add responses loading test`
- `chore: update dependencies`

Write clear, imperative summaries and include context in the body when needed.

---

## Issue Reports and Feature Requests

Please use GitHub Issues and include:
- Summary of the problem/feature
- Steps to reproduce with actual vs expected behavior
- Environment details (OS, Java version, how you launched the app)
- Screenshots and logs where helpful
- Any workarounds you’ve found

For feature requests, explain the use case and why it matters to users.

---

## Security

- Never commit secrets or credentials.
- If you believe you’ve found a security issue, please report it privately (e.g., via a private security advisory on GitHub). Do not open a public issue with exploit details.

---

## Code of Conduct

Be respectful and constructive. We aim for inclusive, accessible collaboration. Harassment and rude behavior are not tolerated. If a problem arises, please raise it privately with the maintainers.

---

## Questions

If you have questions, open a discussion or an issue in the repository with the tag `question`. Provide as much context as possible so others can help quickly.

Thanks again for contributing!
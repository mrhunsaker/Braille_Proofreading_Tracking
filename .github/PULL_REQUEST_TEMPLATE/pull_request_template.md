# Pull Request Template

Thank you for contributing to the Braille Tactile Checklist App! Please use this template to provide enough context for reviewers and keep the project maintainable and accessible.

## Summary

- What problem does this PR solve?
- What’s the high-level approach?

## Motivation / Context

- Why is this important to merge now?
- Who benefits (end users, maintainers, etc.)?

## Type of Change

- [ ] feat: New feature
- [ ] fix: Bug fix
- [ ] docs: Documentation updates only
- [ ] refactor: Code change that neither fixes a bug nor adds a feature
- [ ] perf: Performance improvement
- [ ] test: Adding or updating tests
- [ ] style: Formatting, white-space, etc. (no code change)
- [ ] chore: Build/CI/auxiliary changes

Does this introduce a breaking change?
- [ ] Yes (explain below)
- [ ] No

If breaking:
- Migration/upgrade notes:
- Impacted interfaces:

## Related Issues

- Closes #
- Relates to #

## Changes

- Brief bullet list of notable code changes:
  - …
  - …

### UI / UX Changes

- Screenshots or short screen recording (if applicable):
- Any updated keyboard shortcuts, focus traversal, or component order?

### Database / Persistence

- Schema changes (if any):
- Migration strategy (safe and idempotent, backup/rename steps):
- Backward compatibility maintained? [Yes/No]

### PDF Export (if applicable)

- Title position and size preserved? (14 pt at top)
- Body font 12 pt (JetBrains Mono when available; fallback otherwise)
- Margins and wrapping: US Letter, 1-inch margins, plain text wrapping

### Accessibility Considerations

- Accessible names and descriptions added to new controls?
- Focus traversal updated logically?
- Keyboard navigation preserved (TAB/Shift+TAB; shortcuts)?
- Status announcements occur for significant actions?

### Security / Privacy

- Any new file/network access?
- Sensitive data handling?

## How to Test

Provide clear steps to validate this change end to end.

1. Build the app:
   ```bash
   mvn clean verify
   ```
2. Run the app:
   ```bash
   java -jar target/braille-tactile-checklist-app-*-shaded.jar
   ```
3. Test steps:
   - …
   - …
4. Expected results:
   - …
   - …

## Checklist

- [ ] Build passes locally: `mvn clean verify`
- [ ] Javadocs pass with strict doclint: `mvn site`
- [ ] License headers applied/verified:
  - [ ] `mvn process-sources` (auto-format headers)
  - [ ] Headers present on new/modified files (Java/XML/Markdown)
- [ ] Accessibility validated (focus order, accessible names/descriptions, keyboard navigation)
- [ ] Database changes (if any) are safe, idempotent, and documented
- [ ] No secrets, credentials, or sensitive data committed
- [ ] README and other docs updated as needed
- [ ] Tests added/updated or manual testing notes included
- [ ] Conventional commit style in commit messages (recommended)

## Performance Impact

- Any notable performance considerations (UI table rendering, DB operations, PDF generation)?
- Benchmarks or rough estimates (optional):

## Rollout / Backout Plan

- Rollout steps:
- Backout steps (if needed):
- Data migration revert strategy (if applicable):

## Notes for Reviewers

- Areas that need extra attention:
- Follow-ups planned for future PRs:

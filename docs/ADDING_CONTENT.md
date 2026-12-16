# Edit the offline book
Use UTF-8 in content/book.json. Copy a complete chapter and replace every field. Give it a permanent lowercase ID. Reuse school and path spellings for existing groups. Each thought needs a unique chapter-prefixed ID, original paraphrase, question and interpretation. Each term has a unique word and a meaning. Lesson blocks are sequential paragraphs. Keep the final practical exercise and reasoning check specific.

Append rather than reorder chapters. Reordering can change future daily rotations. Preserve existing IDs, path leaders and term spelling. Update docs/CONTENT_SOURCES.md. Run python scripts/validate.py and gradlew.bat testDebugUnitTest assembleDebug. Inspect search, attribution, offline reading and the smallest widget before release.

## Study edition
Run the offline validator after editing content/questions.json or content/thinkers.json. Use course IDs from content/study.json and bundled Gutenberg IDs only. Thought Lab records require a study ID as well as a title, caseText and reply. Keep their titles stable to preserve saves and their prompts stable to preserve links to previous journal responses. Rebuild licensed content through scripts/study.py as documented in STUDY.md.

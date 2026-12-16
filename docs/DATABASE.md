# Local data
Room schema 1 lives in app/schemas. Diary contains a random ID, modification timestamp and authenticated ciphertext. The encrypted JSON contains the body, title, prompt, tags, dates, folder and pin flag. Selection keys combine local date and content filter. Record contains nonprivate preferences, bookmarks, lesson checkpoints, passage digests, collections, practice state and per-widget JSON. DataStore holds theme. The bundled book never owns private data.

Use withTransaction for multi-row writes. Keep all exported schemas. For version 2, implement an explicit Migration, add it to the builder and test it with MigrationTestHelper against populated schema 1. Verify decrypted text and orphaned references. Never enable destructive fallback. There is no earlier schema to migrate.

Highlight anchors use SHA-256 of the passage within its lesson. Changed passages do not receive unrelated highlights. Carry forward the stable IDs for chapters and thoughts. Title-derived concept and lab IDs currently require migration when renamed.

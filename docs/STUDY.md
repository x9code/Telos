# Study edition · 0.3

Learn opens a sequence of 12 foundation courses and two courses for further study. The 69 readings contain about 241,000 words including headings, references and exercises. The glossary preserves 318 contextual definitions (287 distinct terms ignoring case). Multiple accounts of the same term can be compared. Recall draws ten distinct terms per round and offers a review of missed definitions. The self-assessment lasts for that round.

The 65 entries in the thinker index are reading questions linked to passages. They are separate from the ten longer Telos profiles and daily paraphrases. The 69 original reflection questions each pair a course reading with another lesson and a bundled book. These thematic pairings are editorial suggestions. The book need not share the chapter author's position. The twenty Thought Lab scenarios are adaptations or original applications of problems discussed in their linked readings. They are available without recording a journal entry.

## Text credits

These adaptations use [Creative Commons Attribution 4.0 International](https://creativecommons.org/licenses/by/4.0/). See the [licence text](CC-BY-4.0.txt). The authors and publishers have not endorsed Telos.

* [Introduction to Philosophy](https://github.com/openstax/osbooks-introduction-philosophy/tree/ec2804507cf93609bcdd72cc2f2f5aea054a8ae5), OpenStax, Rice University. Senior contributing author Nathan Smith with Gregory Browne, Parish Conkling, Naomi Friedman, Allison Fritz, Daniel Garro, Jeremy Gallegos, Jon Gill, Gayle Horton, Maryellen Lo Bosco, Rebecca A. Longtin, Corey McCall and Kurt Stuke. Text and glossary use the [licence at the pinned revision](https://github.com/openstax/osbooks-introduction-philosophy/blob/ec2804507cf93609bcdd72cc2f2f5aea054a8ae5/LICENSE). The 53 sections follow collection order. IDs are source module names. The four glossary entries from chapter introductions appear with the following section.
* [Introduction to Philosophy: Philosophy of Mind](https://openlibrary-repo.ecampusontario.ca/jspui/handle/123456789/637), Rebus Community. Eran Asoulin, Paul Richard Blum, Tony Cheng, Daniel Haas, Jason Newman, Henry Shevlin and Elly Vintiadis. Edited by Heather Salazar and Christina Hendricks. Chapters 1–8.
* [Introduction to Philosophy: Ethics](https://openlibrary-repo.ecampusontario.ca/jspui/handle/123456789/732), Rebus Community. Frank Aragbonfoh Abumere, Douglas Giles, Ya-Yun (Sherry) Kao, Michael Klenk, Joseph Kranak, Kathryn MacKay, Jeffrey Morgan and Paul Rezkalla. Edited by George Matthews and Christina Hendricks. Chapters 1–8.

The edition preserves the authors’ discussions and inline citations in plain text. It omits front matter, images and many learning aids including embedded media and external question banks. Tables become rows and five causal diagrams become descriptions. One malformed mathematical example in the discussion of justification becomes an equivalent division exercise. Some references point to material available only in the originals. Excerpts and quotations cited within the books remain attributed to their respective sources. Do not extract them into the daily pool. The text and editorial links still need independent review before publication.

## Rebuilding the edition

Download the three archives into one directory outside the project using these names.

- [course.zip](https://codeload.github.com/openstax/osbooks-introduction-philosophy/zip/ec2804507cf93609bcdd72cc2f2f5aea054a8ae5)
- [637.epub](https://openlibrary-repo.ecampusontario.ca/jspui/bitstream/123456789/637/2/Introduction-to-Philosophy-Philosophy-of-Mind-1578807762.epub)
- [732.epub](https://openlibrary-repo.ecampusontario.ca/jspui/bitstream/123456789/732/2/Introduction-to-Philosophy-Ethics-1596308231.epub)

Run `python scripts/study.py <directory>` with Python 3.10 or newer. It verifies SHA-256 digests before extracting selected text into content/study.json. Run `python scripts/validate.py` to check links. The original questions and index live in content/questions.json and content/thinkers.json. Keep article identifiers stable across upgrades. Reading positions use paragraph indices. If paragraphs move, migrate positions before releasing. No network access or archive downloads are needed to build or read the packaged study edition.

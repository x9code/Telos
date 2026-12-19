# Edition 1 review
All 30 passages are original paraphrases. No direct historical quotations are certified. These links identify works consulted. All 30 require independent passage-level checking and rights review before publication. Socrates is mediated by Plato. Laozi is a traditional attribution. School labels are teaching groupings. A grouped school page draws on the included profiles and cannot represent every strand.

- Epictetus — [Enchiridion §§1, 5, 8](https://classics.mit.edu/Epictetus/epicench.html)
- Marcus Aurelius — [Meditations, book IV](https://classics.mit.edu/Antoninus/meditations.4.four.html)
- Epicurus — [Letter to Menoeceus](https://classics.mit.edu/Epicurus/menoec.html)
- Aristotle — [Nicomachean Ethics II, 1–6](https://classics.mit.edu/Aristotle/nicomachaen.2.ii.html)
- Socrates — [Plato, Apology 20–23, 29–30, 38](https://classics.mit.edu/Plato/apology.html)
- Confucius — [Analects 2.11–2.17](https://ctext.org/analects/wei-zheng/ens)
- David Hume — [An Enquiry Concerning Human Understanding IV–V, X](https://www.gutenberg.org/files/9662/9662-h/9662-h.htm)
- Laozi — [Daodejing 8, 11, 48](https://www.gutenberg.org/files/216/216-h/216-h.htm)
- John Stuart Mill — [Utilitarianism II and On Liberty II–III](https://www.gutenberg.org/files/11224/11224-h/11224-h.htm) and [On Liberty](https://www.gutenberg.org/files/34901/34901-h/34901-h.htm)
- Thomas Hobbes — [Leviathan XIII–XV, XVII](https://www.gutenberg.org/files/3207/3207-h/3207-h.htm)

Automated checks found no duplicate chapter or thought IDs, duplicate prompt text, missing chapter URLs or broken thought prefixes. These checks do not establish historical accuracy. The two thought experiments are original retellings. Add specialist sources for the Ship of Theseus and Nozick’s experience machine in the next editorial pass. Original exercises, interpretations and templates are distinct from source text.

See [Study edition](STUDY.md) for the separate licensed textbooks, glossary, reader questions and Thought Lab links.

## Offline dictionary

The Dictionary action looks up selected text locally. Telos uses the book and study glossaries, short original usage notes in `content/usage.tsv`, and an adapted index of [WordNet 3.0](https://wordnet.princeton.edu/). The packaged [copyright notice and licence](../content/wordnet/LICENSE.txt) also appear in the dictionary.

To regenerate the English data, download the [WordNet archive](https://raw.githubusercontent.com/nltk/nltk_data/gh-pages/packages/corpora/wordnet.zip) and run `python scripts/dictionary.py path/to/wordnet.zip`. The script checks the archive digest, keeps up to two senses per part of speech and divides the index into small files for offline lookup. The APK contains the finished index.

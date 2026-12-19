"""Rebuild offline definitions with python scripts/dictionary.py path/to/wordnet.zip.

Input: https://raw.githubusercontent.com/nltk/nltk_data/gh-pages/packages/corpora/wordnet.zip
Princeton WordNet 3.0. Keep the licence with the adapted index and glosses.
"""
from collections import defaultdict
from hashlib import sha256
from pathlib import Path
import sys
from zipfile import ZipFile

archive = Path(sys.argv[1])
if sha256(archive.read_bytes()).hexdigest() != "cbda5ea6eef7f36a97a43d4a75f85e07fccbb4f23657d27b4ccbc93e2646ab59":
    raise ValueError("Expected the WordNet 3.0 archive")
out = Path(__file__).resolve().parents[1] / "content" / "wordnet"
out.mkdir(exist_ok=True)
words = defaultdict(list)
exceptions = defaultdict(list)
with ZipFile(archive) as z:
    (out / "LICENSE.txt").write_bytes(z.read("wordnet/LICENSE"))
    for pos, label in (("noun", "noun"), ("verb", "verb"), ("adj", "adjective"), ("adv", "adverb")):
        glosses = {}
        for raw in z.open("wordnet/data." + pos):
            if raw.startswith(b" "):
                continue
            line = raw.decode().strip()
            glosses[line[:8]] = line.split("| ", 1)[1].split('; "', 1)[0].strip()
        for raw in z.open("wordnet/index." + pos):
            if raw.startswith(b" "):
                continue
            parts = raw.decode().split()
            lemma = parts[0].replace("_", " ")
            # The index orders meanings by usage. Include two senses per part of speech.
            for offset in parts[-int(parts[2]):][:2]:
                words[lemma].append(label + "\t" + glosses[offset])
        for raw in z.open("wordnet/" + pos + ".exc"):
            word, *bases = raw.decode().strip().replace("_", " ").split()
            exceptions[word].extend(bases)

with (out / "exceptions.tsv").open("w", encoding="utf8", newline="\n") as f:
    for word, forms in sorted(exceptions.items()):
        f.write("\t".join([word] + sorted(set(forms))) + "\n")
# An Android lookup opens only the relevant small compressed asset.
buckets = [[] for _ in range(128)]
for word, entries in sorted(words.items()):
    buckets[sum(map(ord, word)) % 128].append("\t".join([word] + entries) + "\n")
for i, bucket in enumerate(buckets):
    (out / f"{i}.tsv").write_text("".join(bucket), encoding="utf8", newline="\n")
print(len(words), "headwords")

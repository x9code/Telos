"""Check the offline edition without Android or network dependencies."""
import json
import re
from pathlib import Path

book = json.loads((Path(__file__).resolve().parents[1] / "content/book.json").read_text(encoding="utf8"))
assert book["version"] == 1 and book["kind"] == "PARAPHRASE"
assert book["language"] == "en" and book["license"] and book["review"]
chapters = book["chapters"]
thoughts = [q for c in chapters for q in c["thoughts"]]
terms = [t["word"] for c in chapters for t in c["terms"]]
ids = [c["id"] for c in chapters + thoughts]
for group in (ids, terms, [q["text"] for q in thoughts], [q["question"] for q in thoughts]):
    assert len(group) == len(set(group)), "Duplicate entry"
assert all(re.fullmatch("[a-z][a-z0-9-]+", key) for key in ids)
for chapter in chapters:
    assert all(chapter.values()) and chapter["url"].startswith("https://")
    assert len(chapter["blocks"]) >= 3 and len(" ".join(chapter["blocks"]).split()) >= 90
    for q in chapter["thoughts"]:
        assert q["id"].startswith(chapter["id"] + "-")
        assert q["question"].endswith("?") and q["reading"] and q["text"]
counts = {
    "profiles": len(chapters),
    "schools": len(set(c["school"] for c in chapters)),
    "concepts": len(terms),
    "paraphrases": len(thoughts),
    "questions": len(set(q["question"] for q in thoughts)),
    "paths": len(set(c["path"] for c in chapters)),
    "lessons": len(chapters),
    "practices": len(set(c["practice"] for c in chapters)),
    "templates": len(book["templates"]),
    "experiments": len(book["labs"]),
}
for key, minimum in zip(counts, [10,5,20,30,20,3,10,10,15,2]):
    assert counts[key] >= minimum, key
print(counts)
print(book["review"])

# The study texts are separately licensed and never enter the daily paraphrase pool.
content = Path(__file__).resolve().parents[1] / "content"
def read_json(filename):
    return json.loads((content / filename).read_text(encoding="utf8"))

study = read_json("study.json")
prompts = read_json("questions.json")
people = read_json("thinkers.json")
offline = {e["id"] for e in read_json("editions.json") if e.get("sha")}
units = {u["id"]: u for u in study["units"]}
assert len(units) == len(study["units"]) == 69
assert len(study["courses"]) == 14 and len(study["credits"]) == 3
assert {u["course"] for u in units.values()} == set(range(14))
assert set(prompts) == set(units)
assert len(set(p["prompt"] for p in prompts.values())) == len(units)
assert len(set(p["name"] for p in people)) == len(people) == 65
assert all(p["lesson"] in units and p["question"].endswith("?") for p in people)
assert len(book["labs"]) == len(set(lab["title"] for lab in book["labs"])) == 20
assert all(lab["study"] in units and lab["reply"] for lab in book["labs"])
for key, unit in units.items():
    prompt = prompts[key]
    assert prompt["book"] in offline and prompt["related"] in units and prompt["related"] != key
    assert prompt["prompt"].endswith("?") and unit["author"] and unit["title"]
    assert re.fullmatch("[mr][0-9]+", key)
    assert all(k.strip() and v.strip() for k,v in unit["terms"].items())
    for block in unit["blocks"]:
        assert block["kind"] in {"heading", "text", "quote", "row"}
        assert block["body"].strip() and "#exercise" not in block["body"]
definitions = sum(len(u["terms"]) for u in units.values())
assert definitions == 318
print("Study edition", len(units), "readings,", definitions, "glossary entries,", len(people), "thinker links")

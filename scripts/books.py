"""Rebuild with books.py pg_catalog.csv path/to/numbered-texts or validate with no arguments."""
import csv
import unicodedata
import hashlib
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "content"
INDEX = ROOT / "editions.json"
OFFLINE = ROOT / "books"
ORDER = [2680,1656,2388,216,2017,871,1497,1600,1657,1658,1643,8438,1974,3207,59,9662,34901,11224,4363,1998,10615,7370,1232,2130,769,71,205,785,3330,4280,10616,4705,3800,1726,1636,1642,1572,1672,1750,621,575,246,61]
TITLES = {
    2388: "Bhagavad Gita · The Song Celestial", 2017: "The Dhammapada",
    59: "Discourse on the Method", 3330: "The Analects of Confucius",
    871: "The Golden Sayings of Epictetus", 216: "Tao Te Ching · The Tao Teh King",
    8438: "The Nicomachean Ethics", 10615: "An Essay Concerning Humane Understanding · I",
    10616: "An Essay Concerning Humane Understanding · II",
}
def clean(text):
    return " ".join(text.split())


def rebuild(catalog, texts):
    OFFLINE.mkdir(exist_ok=True)
    editions = []
    with open(catalog, encoding="utf-8-sig") as source:
        for r in csv.DictReader(source):
            if r["Type"] != "Text":
                continue
            number = int(r["Text#"])
            if not (number in ORDER or "philosoph" in (r["Bookshelves"] + r["Subjects"]).lower()
                    or re.search(r"\b(B|BC|BD|BJ|BH)\b", r["LoCC"])):
                continue
            item = dict(id=number, title=TITLES.get(number, clean(r["Title"])),
                        author=clean(r["Authors"]), lang=r["Language"], subjects=clean(r["Subjects"]))
            if number in ORDER:
                file = Path(texts) / f"{number}.txt"
                data = file.read_bytes()
                item["sha"] = hashlib.sha256(data).hexdigest()
                (OFFLINE / file.name).write_bytes(data)
            languages = dict(zip(
                "ca cs de el en eo es fi fr fy grc he hu is it la nl pt sv tl zh".split(),
                "Catalan Czech German Greek English Esperanto Spanish Finnish French Frisian AncientGreek Hebrew Hungarian Icelandic Italian Latin Dutch Portuguese Swedish Tagalog Chinese".split()))
            words = " ".join(languages.get(code.strip(), code) for code in item["lang"].split(";"))
            combined = " ".join((item["title"],item["author"],item["subjects"],words)).lower()
            item["index"] = "".join(c for c in unicodedata.normalize("NFD",combined) if c.isalnum())
            editions.append(item)
    editions.sort(key=lambda r: (ORDER.index(r["id"]) if r["id"] in ORDER else len(ORDER), r["title"].casefold()))
    INDEX.write_text(json.dumps(editions, ensure_ascii=False, indent=1), encoding="utf8")


def check():
    items = json.loads(INDEX.read_text(encoding="utf8"))
    assert len(items) == len({i["id"] for i in items}) >= 3000
    for i in items:
        assert i["id"] > 0 and i["title"]
        if "sha" in i:
            data = (OFFLINE / (str(i["id"]) + ".txt")).read_bytes()
            assert hashlib.sha256(data).hexdigest() == i["sha"], i["id"]
            text = data.decode("utf-8")
            assert f'#{i["id"]}]' in text[:5000], i["id"]
            assert "*** START OF" in text and "*** END OF" in text and "1.E.1." in text, i["id"]
    assert [i["id"] for i in items if "sha" in i] == ORDER
    assert {int(p.stem) for p in OFFLINE.glob("*.txt")} == set(ORDER)
    print(len(items), "catalogue entries,", len(ORDER), "offline texts")


if __name__ == "__main__":
    if len(sys.argv) > 1:
        rebuild(*sys.argv[1:])
    check()


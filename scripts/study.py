"""Rebuild the study edition from the three exact archives listed in docs/STUDY.md."""
import hashlib
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
REV = "ec2804507cf93609bcdd72cc2f2f5aea054a8ae5"
OPEN = "https://github.com/openstax/osbooks-introduction-philosophy/tree/" + REV
courses, units, credits = [], [], []


def source(name, digest):
    path = Path(sys.argv[1]) / name
    assert hashlib.sha256(path.read_bytes()).hexdigest() == digest
    return ZipFile(path)


def xml(data):
    root = ET.fromstring(data)
    for a in root.iter():
        a.tag = a.tag.split("}")[-1]
    return root


def clean(s):
    return " ".join(s.replace("\xad", "").replace("↵", "").split())


def text(a):
    return clean("".join(a.itertext()))


def add(key, title, author, blocks, terms=None):
    units.append(dict(id=key, course=len(courses)-1, title=title, author=author,
                      blocks=[dict(kind=k, body=t) for k,t in blocks if t],
                      terms=terms or {}))


def flatten(a, bullet=""):
    tag = a.tag
    style = a.get("class", "")
    if tag in {"figure","media","image","exercise","hr","img"} or style in {
        "review-questions","media-video","media-podcast","philo-connections","read-philosopher",
        "learning-objectives","wp-caption-text","chapter-title-wrap"
    } or "wp-caption " in style:
        return
    if tag in {"para","p","quote","li","item"}:
        body = clean((a.text or "")+"".join(
            ("".join(b.itertext()) if b.tag not in {"ul","ol","list","figure","table"} else "")+
            (b.tail or "") for b in a))
        if body:
            if body.startswith(("the original illustration", "the accompanying table")):
                body = body[0].upper()+body[1:]
            body = body.replace("table summaries these","table summarizes these")
            body = body.replace("The original illustration illustrates three forms of reasoning are used", "Three forms of reasoning are used")
            yield ("quote" if tag=="quote" else "text", bullet+body)
        for b in a:
            if b.tag in {"ul","ol","list","table"}:
                yield from flatten(b)
    elif tag in {"list","ul","ol"}:
        numbered = tag=="ol" or a.get("list-type")=="enumerated"
        for i,b in enumerate(a,1):
            yield from flatten(b, f"{i}. " if numbered else "• ")
    elif tag in {"tr","row"}:
        yield ("row", "   ·   ".join(text(b) for b in a if text(b)))
    elif tag in {"title","h2","h3","h4","caption"} or style=="textbox__header":
        if text(a):
            yield ("heading",text(a))
    else:
        label = {"summary":"In brief","think-philosopher":"Think it through",
                 "write-philosopher":"Writing exercise","references":"References",
                 "footnotes":"Notes"}.get(style)
        if label and not a.findtext("title"):
            yield ("heading",label)
        for b in a:
            yield from flatten(b)


def foundations():
    z = source("course.zip","4f9dd0b6ce551694db423b508056c0b14354ac2e3a2acbe38a3639a07e39b812")
    prefix = z.namelist()[0]
    def module(key):
        return xml(z.read(prefix+"modules/"+key+"/index.cnxml"))
    authors = next(a for a in module("m00077").iter("section") if a.findtext("title")=="Contributing Authors")
    by = "Nathan Smith (senior contributing author), " + ", ".join(clean(a).split(",")[0] for a in authors.find("para").itertext())
    credits.append(dict(by=by, source=OPEN, title="Introduction to Philosophy · OpenStax, Rice University"))
    book = xml(z.read(next(n for n in z.namelist() if n.endswith(".collection.xml"))))
    for group in book.iter("subcollection"):
        courses.append(dict(title=text(group[0]),credit=0))
        intro, *sections = list(group.iter("module"))
        extra = module(intro.get("document")).findall(".//definition")
        for node in sections:
            key = node.get("document")
            r = module(key)
            for link in r.iter("link"):
                if not text(link):
                    target = link.get("target-id","")
                    link.text = ("the accompanying table" if target.startswith("table") else
                                 "the original illustration" if target else link.get("url",""))
            for br in r.iter("newline"):
                br.text = " • "
            for math in r.iter("math"):
                assert text(math) == "31332=444"
                math.remove(math[0])
                math.text = "1332 ÷ 3 = 444"
            terms = {text(d.find("term")):text(d.find("meaning")) for d in extra+r.findall(".//definition")}
            extra = []
            add(key,text(r[0]),"OpenStax",flatten(r.find("content")),terms)


def rebus(code, digest, title):
    z = source(code+".epub",digest)
    by = text(xml(z.read("OEBPS/copyright.html")).find(".//body")).split(" by ")[-1].split(" is licensed")[0]
    credits.append(dict(by=by,source="https://openlibrary-repo.ecampusontario.ca/jspui/handle/123456789/"+code,
                        title="Introduction to Philosophy: "+title+" · Rebus Community"))
    courses.append(dict(title=title+" in depth",credit=len(credits)-1))
    diagrams = iter(["P grounds M.", "P grounds M, which causes M¹.",
                     "P grounds M, P¹ grounds M¹, and M causes M¹.",
                     "M causes M¹. In the second model M also causes P¹, which grounds M¹.",
                     "P causes P¹. Each grounds its respective mental property, M or M¹."])
    for i,name in enumerate(sorted(n for n in z.namelist() if n.startswith("OEBPS/chapter-")),1):
        r = xml(z.read(name))
        for br in r.iter("br"):
            br.text=" • " if "line-height" not in br.get("style","") else ""
        for sup in r.iter("sup"):
            if sup.find("a") is not None:
                sup.text=" ["+text(sup)+"]"
                sup.remove(sup.find("a"))
        for img in r.iter("img"):
            alt = img.get("alt","")
            img.text = next(diagrams) if alt.startswith("\\begin") else alt
        add("r"+code+str(i),text(r.find(".//*[@class='chapter-title']")),
            text(r.find(".//*[@class='chapter-author']")),flatten(r.find(".//*[@class='ugc chapter-ugc']")))


if __name__ == "__main__":
    foundations()
    rebus("637","38196248058c1de9835a8bd44c92fa08cbb5afff2933abe2fadbbe714504bca4","Philosophy of Mind")
    rebus("732","3eb6477f5f8f95278920bc940d6c1f67df502026b48d7b195ef57c6b5297dfaa","Ethics")
    data = dict(courses=courses,units=units,credits=credits)
    (ROOT/"content/study.json").write_bytes((json.dumps(data,ensure_ascii=False,indent=1)+"\n").encode())
    print(len(units),sum(len(u["terms"]) for u in units),sum(len(b["body"].split()) for u in units for b in u["blocks"]))



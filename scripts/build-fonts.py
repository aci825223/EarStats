#!/usr/bin/env python3
"""Regenerate the bundled theme fonts as subsets of their OFL sources.

Usage (isolated mode, because it parses downloaded font files):

    python -I scripts/build-fonts.py <dir-with-source-fonts>

Source files, taken from google/fonts at commit ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9:

    ofl/outfit/Outfit[wght].ttf
    ofl/notoserifsc/NotoSerifSC[wght].ttf
    ofl/dmmono/DMMono-Regular.ttf
    ofl/dmmono/DMMono-Medium.ttf
    ofl/outfit/OFL.txt, ofl/notoserifsc/OFL.txt, ofl/dmmono/OFL.txt

What it does:
  * scans app/src/main for every character that can reach the UI (string literals and
    resources, comments excluded) and keeps only those glyphs;
  * each font keeps just the characters it covers: the two Latin faces hold Latin, digits
    and punctuation, the CJK serif holds the Chinese characters. Compose falls back
    per character, so a Chinese string set in Outfit shows its digits in Outfit and the
    rest in the system face, exactly as in the design mock-ups;
  * writes the subsets to app/src/main/res/font/;
  * copies the three OFL licence texts to app/src/main/assets/fonts/.

Run it again whenever UI strings gain characters the subsets do not have yet
(an uncovered glyph silently falls back to the system font). Requires fonttools.
"""
import os
import shutil
import sys
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont

ROOT = Path(__file__).resolve().parent.parent
SRC = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else None
OUT_FONT = ROOT / "app/src/main/res/font"
OUT_LICENCE = ROOT / "app/src/main/assets/fonts"

ASCII = "".join(chr(c) for c in range(0x20, 0x7F))

# (source file, output name, licence family, extra glyphs)
JOBS = [
    ("Outfit[wght].ttf", "outfit_variable.ttf", "outfit", "·–—‘’“”…°×−+"),
    ("NotoSerifSC[wght].ttf", "noto_serif_sc_variable.ttf", "notoserifsc", "·–—‘’“”…°×−+"),
    ("DMMono-Regular.ttf", "dm_mono_regular.ttf", "dmmono", "·–—‘’“”…°×−+"),
    ("DMMono-Medium.ttf", "dm_mono_medium.ttf", "dmmono", "·–—‘’“”…°×−+"),
]


def kotlin_string_chars(text: str) -> set:
    """Characters inside Kotlin string/char literals, ignoring comments."""
    out = set()
    i, n = 0, len(text)
    while i < n:
        ch = text[i]
        two = text[i:i + 2]
        if two == "//":
            j = text.find("\n", i)
            i = n if j < 0 else j
        elif two == "/*":
            j = text.find("*/", i + 2)
            i = n if j < 0 else j + 2
        elif text[i:i + 3] == '"""':
            j = text.find('"""', i + 3)
            j = n if j < 0 else j
            out.update(text[i + 3:j])
            i = n if j == n else j + 3
        elif ch == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"' or text[j] == "\n":
                    break
                j += 1
            out.update(text[i + 1:j])
            i = j + 1
        elif ch == "'":
            j = i + 1
            while j < n and j < i + 4:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == "'":
                    break
                j += 1
            out.update(text[i + 1:j])
            i = j + 1
        else:
            i += 1
    return out


def xml_text_chars(text: str) -> set:
    out = set()
    i, n = 0, len(text)
    while i < n:
        if text.startswith("<!--", i):
            j = text.find("-->", i + 4)
            i = n if j < 0 else j + 3
        else:
            j = text.find("<!--", i)
            j = n if j < 0 else j
            out.update(text[i:j])
            i = j
    return out


def ui_charset() -> str:
    chars = set(ASCII)
    for path in (ROOT / "app/src/main").rglob("*"):
        if path.suffix == ".kt":
            chars |= kotlin_string_chars(path.read_text(encoding="utf-8", errors="ignore"))
        elif path.suffix == ".xml":
            chars |= xml_text_chars(path.read_text(encoding="utf-8", errors="ignore"))
    return "".join(sorted(c for c in chars if c >= " "))


def build(source: Path, target: Path, text: str) -> None:
    font = TTFont(source)
    covered = set(font.getBestCmap())
    text = "".join(c for c in text if ord(c) in covered)
    options = subset.Options()
    options.layout_features = ["kern", "liga", "tnum", "lnum", "pnum", "case"]
    options.name_IDs = [0, 1, 2, 3, 4, 6, 13, 14]
    options.notdef_outline = True
    options.hinting = False
    sub = subset.Subsetter(options)
    sub.populate(text=text)
    sub.subset(font)
    font.save(target)
    cmap = font.getBestCmap()
    missing = [c for c in text if ord(c) not in cmap and c != " "]
    axes = [(a.axisTag, a.minValue, a.maxValue) for a in font["fvar"].axes] if "fvar" in font else []
    # ascii() keeps the report printable on GBK consoles; a missing glyph is a real problem.
    print("%-30s %8.1f KB  glyphs=%-5d axes=%s%s" % (
        target.name, target.stat().st_size / 1024, len(font.getGlyphOrder()), axes,
        "  MISSING: " + ascii("".join(missing)) if missing else ""))
    if missing:
        raise SystemExit("%s lacks %d glyph(s); add a source with them" % (target.name, len(missing)))


def find_licence(source_dir: Path, family: str) -> Path:
    for candidate in sorted(source_dir.glob("*%s*OFL*.txt" % family.lower())):
        return candidate
    raise SystemExit("licence text for %s not found in %s" % (family, source_dir))


def main() -> None:
    if SRC is None or not SRC.is_dir():
        raise SystemExit(__doc__)
    text = ui_charset()
    print("UI characters: %d (%d non-ASCII)" % (len(text), sum(1 for c in text if ord(c) > 0x7F)))
    OUT_FONT.mkdir(parents=True, exist_ok=True)
    OUT_LICENCE.mkdir(parents=True, exist_ok=True)
    for source_name, out_name, _, extra in JOBS:
        build(SRC / source_name, OUT_FONT / out_name, text + extra)
    print("Note: the script accepts any file matching *<family>*OFL*.txt in the source folder.")
    for family, out_name in [("outfit", "OFL-Outfit.txt"), ("notoserifsc", "OFL-NotoSerifSC.txt"), ("dmmono", "OFL-DMMono.txt")]:
        shutil.copyfile(find_licence(SRC, family), OUT_LICENCE / out_name)
        print("licence -> assets/fonts/%s" % out_name)


if __name__ == "__main__":
    main()

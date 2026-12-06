#!/usr/bin/env python3
"""Clean a validated word list using a Language subclass's scored alphabet.

Usage: clean_from_class.py <Language.java> <input> <output>

The allowed characters are the union of all characters appearing in the
class's letterPoints keys (so every character of a kept word has a tile
score, directly or as part of a digraph tile). Keeps lowercase words of
length 3..9, deduplicated and sorted.
"""
import re
import sys

cls, src, dst = sys.argv[1], sys.argv[2], sys.argv[3]

text = open(cls, encoding="utf-8").read()
keys = re.findall(r'letterPoints\.put\("([^"]+)"', text)
allowed = set()
for k in keys:
    allowed.update(k)   # characters of each tile key (e.g. "qu" -> q,u)

words = set()
with open(src, encoding="utf-8", errors="replace") as fh:
    for raw in fh:
        w = raw.strip().lower()
        if 3 <= len(w) <= 9 and w and all(c in allowed for c in w):
            words.add(w)

out = sorted(words)
with open(dst, "w", encoding="utf-8") as fh:
    fh.write("\n".join(out) + "\n")
print(f"{len(out)} words  (alphabet size {len(allowed)}) -> {dst}")

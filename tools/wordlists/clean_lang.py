#!/usr/bin/env python3
"""Clean a raw word list into a Relexica dictionary for a given alphabet.

Usage: clean_lang.py <input> <output> <allowed_lowercase_letters>
Keeps lowercase words made only of the allowed letters, length 3..9,
deduplicated and sorted. The allowed set must match the Language subclass's
letter-score keys (any other letter would have no tile score).
"""
import sys

src, dst, alphabet = sys.argv[1], sys.argv[2], sys.argv[3]
allowed = set(alphabet)
words = set()
with open(src, encoding="utf-8", errors="replace") as fh:
    for raw in fh:
        w = raw.strip().lower()
        if not (3 <= len(w) <= 9):
            continue
        if all(ch in allowed for ch in w):
            words.add(w)

out = sorted(words)
with open(dst, "w", encoding="utf-8") as fh:
    fh.write("\n".join(out) + "\n")
print(f"{len(out)} words -> {dst}")

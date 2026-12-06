# Word lists

Relexica ships **English first**, but it is not English-only by design. The player can choose
between **word lists** (the in-game "lexicon" picker), and a language is included when it has
a word list that meets the bar below. This document explains the architecture, the inclusion
policy, and how to add a list — including a licensed one such as Collins (CSW) later.

## Inclusion policy

A language/word list is included only when its source is both:

1. **Authoritative** — a recognised, game-appropriate list, not a raw spellcheck dictionary.
   (Upstream Lexica used GNU Aspell spellcheck lists for most languages; that is the quality
   problem we are moving away from, so Aspell-derived lists are not re-added wholesale.)
2. **Freely redistributable** — under a licence compatible with this GPLv3 app, or a list we
   are licensed to ship. Record each list's terms in `dictionary.<name>.LICENSE`.

### Candidate lists

| Lang | Source | Licence | Status |
|---|---|---|---|
| English | **SCOWL / 12dicts** (Kevin Atkinson) | permissive / public-domain | planned (M4) — keys `en_US`, `en_GB` |
| Polish | **sjp.pl** "alternatywne" (Polish Alternative Dictionary, `sjp.pl/slownik/ort/`) | GPL‑2 / LGPL‑2.1 / MPL‑1.1 / Apache‑2.0 / CC‑BY‑4.0 — GPLv3-compatible | qualifies; not yet added |
| English | Collins **CSW** / TWL / NWL | proprietary — needs a licence | future, licensed only |

Other languages are added as authoritative free lists are identified; a dedicated research
pass will enumerate which qualify. A language that upstream carried but whose only free source
is Aspell stays out until an authoritative list is found.

## How selection works

- Each word list is a thin subclass of [`English`](../libraries/trie/src/main/java/com/serwylo/lexica/lang/English.java)
  (which defines shared English rules: Scrabble-style letter scores, `q`→`qu` mandatory
  suffix, upper-casing, and the Wiktionary definition URL). A list subclass overrides only
  `getName()`.
- The `name` is the key for everything on disk:
  - source words: `assets/dictionaries/dictionary.<name>.txt`
  - compiled trie: `app/src/main/res/raw/words_<name>.bin` (generated)
  - letter distribution: `app/src/main/res/raw/letters_<name>.txt` (generated)
- Lists are registered in `Language.allLanguages` (keyed by `name`).
- `ChooseLexiconActivity` lists every registered entry and writes the chosen `name` to the
  `"dict"` shared preference. That is the selectable-word-list UI — no extra plumbing needed.

Current lists: `en_US`, `en_GB`.

> Intended source (M4): a game-tuned open list — **SCOWL / 12dicts** (permissive) — replacing
> upstream's GNU Aspell spellcheck lists, which were the cause of word-quality complaints.
> Keep the `en_US` / `en_GB` keys; only the underlying `dictionary.*.txt` contents change.

## Adding a word list (e.g. Collins CSW)

Collins Scrabble Words is **copyrighted** — ship it only under a licence. When you have the
word file, adding it is purely additive (no architecture change):

1. **Subclass** `English` with the new key:
   ```java
   // libraries/trie/src/main/java/com/serwylo/lexica/lang/EnglishCollins.java
   public class EnglishCollins extends English {
       @Override public String getName() { return "en_collins"; }
   }
   ```
2. **Register** it in `Language.allLanguages`:
   ```kotlin
   "en_collins" to EnglishCollins(),
   ```
3. **Add the source** `assets/dictionaries/dictionary.en_collins.txt` (one lowercase word
   per line, 3–9 letters) and a `dictionary.en_collins.LICENSE` recording your Collins
   licence/attribution.
4. **Register it with the build** — add `"en_collins"` to the `languages` array in
   `build.gradle`.
5. **Regenerate** the trie + letter distribution:
   ```fish
   set -x JAVA_HOME $HOME/projects/camaps/tools/jdk-21.0.5+11
   set -x ANDROID_HOME $HOME/projects/camaps/tools/android-sdk
   ./gradlew buildDictionary_en_collins analyseLanguage_en_collins
   ```
6. **Add UI label strings** `pref_dict_en_collins` (and optional `_description`) in
   `app/src/main/res/values/strings.xml`.

That's it — the list then appears in the picker automatically.

### Adding another language (not just another English list)

A non-English language needs its own `Language` subclass (locale, per-letter scores,
mandatory-suffix rules, definition URL) rather than reusing `English`. Upstream shipped many
of these and they remain in git history (removed in commit `8659a78`) — restore the relevant
one with `git show 8659a78^:<path>` rather than writing it from scratch, then regenerate its
trie/letters from the **authoritative** source (not the old Aspell file). Example — Polish:

```fish
git show 8659a78^:libraries/trie/src/main/java/com/serwylo/lexica/lang/Polish.java \
  > libraries/trie/src/main/java/com/serwylo/lexica/lang/Polish.java
# register "pl" in Language.allLanguages and build.gradle `languages`,
# drop the sjp.pl word list into assets/dictionaries/dictionary.pl.txt (+ .LICENSE),
# then: ./gradlew buildDictionary_pl analyseLanguage_pl
```

## Licensing note

- **SCOWL / 12dicts / ENABLE** — permissive/public-domain; safe to bundle in this GPLv3 app.
- **Collins (CSW) / TWL / NWL** — proprietary; require a licence. Keep each list's licence in
  its `dictionary.<name>.LICENSE` file.

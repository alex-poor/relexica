# Word lists

Relexica ships **English first**, but it is not English-only by design. The player can choose
between **word lists** (the in-game "lexicon" picker), and a language is included when it has
a word list that meets the bar below. This document explains the architecture, the inclusion
policy, and how to add a list — including a licensed one such as Collins (CSW) later.

## Policy: one named authority per language, consistent machine-readable feed

Every list names a single **authority** (the official reference dictionary — the final say on
disputes) and is built from a **maintained upstream artifact** aligned to it. Nothing is
hand-maintained. The pipeline is identical for every language:

1. **Validity** — the language's authoritative / Hunspell dictionary (via
   [`wooorm/dictionaries`](https://github.com/wooorm/dictionaries)), each shipped under its
   GPL‑3.0‑compatible licence. (Polish instead uses the **SJP.PL** "wersja do gier słownych"
   game list directly, which is the game-legality authority and fixes upstream #390.)
2. **Common-word pool** — [`hermitdave/FrequencyWords`](https://github.com/hermitdave/FrequencyWords)
   top-50k (MIT), kept only where the validity dictionary accepts the word. A language with no
   frequency list (e.g. Esperanto) uses its full Hunspell form list instead.
3. **Shape** — reduce to lowercase words of length 3–9 over the language's **scored alphabet**
   (so every tile has a score; see the `Language` subclass), deduplicate, sort.

Each list records its authority, data source + licence, frequency pool and build profile in
`dictionary.<name>.LICENSE`. A list must be freely redistributable under a GPLv3‑compatible
licence (or one we are licensed to ship, e.g. a future Collins CSW).

### Languages shipped

| Lang | Authority | Validity feed | Freq pool | Notes |
|---|---|---|---|---|
| English (en_US/en_GB) | 12dicts / SCOWL game list | — | — | `3of6game`, curated game list |
| Catalan (ca) | IEC — DIEC | Hunspell ca | FreqWords ca | beta |
| Croatian (hr_HR) | Hrvatski pravopis | Hunspell hr | FreqWords hr | beta |
| Dutch (nl) | Woordenlijst/OpenTaal | Hunspell nl | FreqWords nl | beta |
| Esperanto (eo) | Akademio de Esperanto | Hunspell eo | — (no freq list) | beta |
| French (fr_FR) | Académie française | Hunspell fr (MPL‑2.0) | FreqWords fr | beta — #395/#386 |
| German (de_DE) | Duden | Hunspell de (igerman98) | FreqWords de | beta — #283 |
| Hungarian (hu) | Magyar helyesírási szótár | Hunspell hu | FreqWords hu | beta |
| Italian (it) | Vocabolario Treccani | Hunspell it | FreqWords it | beta |
| Polish (pl) | **SJP.PL** (game list) | SJP.PL growy | FreqWords pl | fixes #390 |
| Russian (ru) | Gramota.ru | Hunspell ru (MIT) | FreqWords ru | beta — #397/#287 |
| Spanish (es) | RAE — DLE | Hunspell es (Apache‑2.0) | FreqWords es | beta — #303/#259 |
| Swedish (sv) | Svenska Akademien — SAOL | Hunspell sv / DSSO (LGPL‑3) | FreqWords sv | beta — #326 |
| Turkish (tr) | TDK | Hunspell tr (MIT) | FreqWords tr | beta |

New languages ("beta") have not been play-tested by native speakers; English and Polish are not
beta. Letter scores come from the restored upstream `Language` classes where available; Swedish
and Esperanto use approximate frequency-based scores. App **UI** translations are independent of
the word list and localise by device locale (`res/values-<lang>/`).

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

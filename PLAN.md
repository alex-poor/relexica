# Relexica — modernisation plan

A modern, native **English-first** Android rebuild of [Lexica](https://github.com/lexica/lexica),
forked from upstream at commit `4a71963`. English ships first; other languages are included
where an **authoritative, freely-licensed** word list exists (see `docs/WORD_LISTS.md`).

**Licence:** GPL‑3.0 (inherited from upstream and retained — see `GPL-3` / `LICENSES`).
Original authors: Rev. Johnny Healey (Lexic), Peter Serwylo (Lexica). This fork keeps the
full upstream git history and copyright notices as GPLv3 requires.

## Why this fork exists
- Upstream native app is **maintenance-only**: last feature release v3.13.0 (Feb 2024),
  last APK v3.13.1 (Jul 2024). A mid‑2025 dependency/tooling refresh landed on `master`
  (now `compileSdk`/`targetSdk` 35) but was never released.
- The actively developed line, [`web-lexica`](https://github.com/lexica/web-lexica), is a
  **React/Vite PWA**, not a native app, and has no plan to become one — its "Android support"
  only deep-links into the old APK. A modern **native** mobile Lexica is unoccupied territory.
- Modern Android breaks the released build (e.g. settings crash, issue #411).

## Keep vs. strip

| Module | Role | Decision |
|---|---|---|
| `libraries/trie` | Trie dictionary + `Language` subclasses (letter distributions, Scrabble scores) | **Keep** |
| `libraries/liblexica` | Core game logic (board, word solver, scoring) | **Keep** |
| `libraries/trie-builder` | Build-time dictionary→trie compiler | **Keep** (tooling) |
| `libraries/language-analysis` | Generates letter-probability tables | **Keep** — re-run for the new English list |
| `app/` | Activities/UI (Java + Kotlin) | **Modernise incrementally** |

**Strip to English first:** removed non-English `Language` subclasses, dictionaries and tries
(kept `en_GB`, `en_US`) — done in commit `8659a78`, recoverable from git history. Languages
with an authoritative free list are re-added selectively, not wholesale.

## Android fixes (the "unusable" breakage)
- **#411 settings crash** — `ActivityNotFoundException` on implicit intent
  `com.serwylo.lexica.action.CONFIGURE`. Fix: explicit intent. **Verify first** whether the
  unreleased SDK‑35 bump on `master` already resolves it.
- **#419** — lifecycle/memory leaks; cleanup, non-blocking.
- Baseline: `minSdk 21`, `compileSdk`/`targetSdk 35`.

## Word lists (the "official list" goal)

Policy and the add-a-list procedure live in `docs/WORD_LISTS.md`. Inclusion bar:
**authoritative + freely redistributable**. Confirmed candidates so far: English (SCOWL/12dicts),
Polish (sjp.pl, GPLv3-compatible). A later research pass enumerates other qualifying languages.


Upstream English is **GNU Aspell `en_GB`/`en_US`** — a *spellcheck* list, root cause of
word-quality complaints (#58, #180, #313). Plan:
- Replace with a **game-tuned open list**: **ENABLE** (public domain) or **SCOWL/12dicts**
  (permissive, size-tiered). 12dicts is what issue #58 recommends.
- **Re-run `language-analysis`** to regenerate letter distributions + board-generation
  probabilities for the chosen list.
- Keep a slot to drop in licensed **Collins (CSW)/TWL/NWL** later for a "tournament-official"
  mode. Per-language tagging already exists via the `Language` abstraction.

## Borrow from web-lexica (reference, reimplement natively)
- **Screen map:** Home · GameModes · NewGameMode · Preferences · SavedGames · Lexicons ·
  Results (word definitions + board rotation) · letter hints with low-contrast dead letters.
- Not Lexicle (dropped), not Solarized — Relexica uses the **Forkable** brand identity.

## Milestones
1. ✅ Scaffold `relexica` as a GPLv3 fork from upstream `master`; add this plan.
2. Build `master` HEAD; run on an **Android 16 emulator**; confirm #411 reproduces (or is already fixed by the SDK‑35 bump).
3. Strip to English-only.
4. Swap English word list → ENABLE/12dicts; regenerate distributions via `language-analysis`.
5. Fix Android breakage (#411, #419).
6. UI modernisation — **Jetpack Compose, Forkable-branded** (navy/orange/blue, Figtree),
   a fresh modern layout rather than a reskin of upstream. (Lexicle/Wordle mode dropped —
   enough Wordle apps already.)
7. **P2P multiplayer via p2panda** (see below).

## Multiplayer (M7)

Upstream multiplayer is async "share a board": `SharedGameData` Base64-encodes the board +
settings (+ optional score-to-beat) into a `lexica.github.io/…?b=…` link/QR; both players race
the same grid, scores compared. No server. Keep this as the zero-dependency fallback.

Add **live p2p multiplayer with p2panda**, reusing diaswarm's stack:
- **Reuse:** `p2panda-net` over iroh (transport), diaswarm's Android init (`initAndroid`), its
  **vendored+patched iroh** (Android hotfix iroh#4390), and the cargo-ndk/JNI build template
  from `diaswarm/follower`.
- **Drop:** `p2panda-encryption`, spaces/segments, group membership — match state is
  public-per-match. (Optional encryption later for private matches.)
- **Model:** a match = a topic; board = initial shared op; each player's found-words/score =
  an append-only log replicated to peers. Latency-tolerant, not lockstep.
- **Licence:** p2panda-net/core/store/sync 0.7.1 are MIT OR Apache-2.0 (GPLv3-compatible); the
  AGPL `p2panda-rs` crate is *not* used.
- **Constraint:** the native lib is ARM-only → won't run on the x86 emulator. Keep multiplayer
  behind an isolated native module so the pure-JVM core app still builds/runs on x86 for dev.

## Open decisions
- English word list: SCOWL/12dicts chosen — still to pick the **size tier** (difficulty).
- Which additional languages have an authoritative free list (research pass).
- UI strategy: incremental XML modernisation vs. Jetpack Compose rewrite.
- Package id / branding (upstream is `com.serwylo.lexica`).

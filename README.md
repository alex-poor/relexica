# Relexica

**Relexica** is a modern Android word game: you are given a grid of random letters
and race to find as many valid words as possible by tracing paths between adjacent
tiles. It is a fork of [Lexica](https://github.com/lexica/lexica) by Peter Serwylo
and contributors, rebuilt with a new Jetpack Compose UI, a reworked and defensible
word-list pipeline, and the beginnings of peer-to-peer multiplayer.

Relexica is free software under the **GPLv3**, inheriting Lexica's licence. It is an
independent fork and is not affiliated with or endorsed by the upstream Lexica
project.

## What's different from Lexica

- **New UI.** The game has been re-laid-out in Jetpack Compose (Material 3) with
  Forkable branding (navy / orange / blue, the Figtree typeface) rather than
  reskinning the original screens. Edge-to-edge
  layout, a centred board, and fixed edge-swipe gesture handling.
- **Defensible word lists.** Each language draws from a single named authority
  combined with a frequency pool and a Hunspell validity check, so nothing is
  hand-maintained. See [docs/WORD_LISTS.md](./docs/WORD_LISTS.md).
- **Untimed play.** A "no time limit" option in addition to timed and marathon modes.
- **Per-app language.** An in-app UI-language override and a language picker,
  independent of the device locale.
- **Smaller APK.** R8 code shrinking and resource shrinking are enabled for release.
- **Native p2p foundation.** A Rust crate (`native/relexica-net`) cross-compiled with
  cargo-ndk is wired into the build as the basis for live peer-to-peer matches
  (p2panda / iroh). This is in progress — see [Multiplayer](#multiplayer).
- Removed the Wordle-style "Lexicle" mode.
- Application id is `com.relexica`.

## Languages

15 word packs ship today:

English (US & GB), Catalan, German, Esperanto, Spanish, French, Croatian,
Hungarian, Italian, Dutch, Polish, Russian, Swedish, Turkish.

Each pack pairs a frequency-ranked word pool with a dictionary validity check (or a
language's own official game word list where one exists, e.g. Polish via
[sjp.pl](https://sjp.pl/)). The full pipeline, sources and licences are documented
in [docs/WORD_LISTS.md](./docs/WORD_LISTS.md); the generator scripts live under
[tools/wordlists/](./tools/wordlists/). The app UI is localised into many more
languages via the strings carried over from upstream.

## Multiplayer

Two things share the "multiplayer" name:

- **Share a board** (available): challenge a friend with the same board via any
  share target; both play the identical grid and compare scores.
- **Live p2p matches** (in progress, milestone M7): a direct device-to-device
  transport built on [p2panda](https://p2panda.org/) over iroh, so players on the
  same or different networks can host/join a match and see each other's progress
  live. The native library builds and loads today; the transport and match UI are
  being layered on next. Live multiplayer is ARM-only; on other ABIs the core game
  runs and the feature is simply unavailable.

## Building

Relexica targets `compileSdk 36` / `minSdk 23` and builds with **JDK 21**.

```sh
# Debug APK
./gradlew assembleDebug

# Unit tests
./gradlew check
```

The dictionaries are generated from source into app resources as part of the build
(`./gradlew buildDictionaries`). The native p2p library is optional: if the Rust
toolchain and `cargo-ndk` are present the Gradle build cross-compiles it into
`jniLibs` automatically; if not, the build skips it cleanly and the app runs without
the multiplayer transport.

You can also import the project into Android Studio and build/run from there.

## Contributing

Issues and pull requests are welcome at
[github.com/alex-poor/relexica](https://github.com/alex-poor/relexica).

Adding a language means adding a `Language` subclass (tile scores, alphabet, locale)
and generating its word pack per [docs/WORD_LISTS.md](./docs/WORD_LISTS.md).

## Credits & licence

Relexica is built on the work of the [Lexica](https://github.com/lexica/lexica)
authors and the original [Lexic](https://code.google.com/p/lexic). Enormous credit
to that community for the game, the engine, and the localised dictionaries.

Licensed under the **GNU General Public License v3.0** — see [GPL-3](./GPL-3).

# Relexica live multiplayer — design (M7)

Status: design agreed; implementing in steps. This describes the target; code
lands incrementally and may trail this doc.

## Transport (done)

`relexica-net` (Rust, p2panda-net gossip over iroh, cross-compiled for arm64 /
armeabi-v7a) is a dumb pipe:

- `startMatch(code)` → joins the gossip topic derived from the code, returns this
  node's id, keeps the node alive.
- `publishEvent(string)` → broadcast one opaque UTF-8 message to the topic.
- `pollEvents()` → drain messages received since the last call.
- `stopMatch()` → tear the node down.

Peers that derive the same topic from a shared **match code** find each other over
LAN mDNS (same Wi-Fi) or iroh relay/DNS discovery (different networks). All match
logic and the message protocol live in Kotlin, not in the native layer.

## Core principle: snapshots, not deltas

Every recurring broadcast carries current state — "my score is 42", "I'm here" —
never an increment. A peer that misses messages self-heals on the next broadcast;
no replay or catch-up log is needed. The **only** must-deliver message is the
end-of-match result, which is sent with retries and acknowledged.

## Message protocol (Kotlin, `org.json`)

One JSON object per gossip message, tagged by `t`:

| `t` | fields | meaning | cadence |
|-----|--------|---------|---------|
| `hello` | `id`, `name` | presence heartbeat | every ~2 s |
| `start` | `at` (epoch ms), `seed`, `mode`, `lang`, `duration` | host starts the match | once, retried |
| `score` | `id`, `s` | running score snapshot | on each found word + every ~2 s |
| `result` | `id`, `name`, `s`, `words[]` | final score + word list | at end, retried until acked |
| `ack` | `id`, `of` (peer id) | acknowledges a peer's `result` | on receiving a result |

`id` is the short (8-char) node id — stable identity. `name` is cosmetic; a per
player colour is derived from `id`.

## Identity

A one-time **display name** stored in preferences (prompted on first entry to a
match, editable in settings). Broadcast in `hello`/`score`/`result`.

## Presence

Each peer broadcasts `hello` every ~2 s. The lobby keeps a map of peers with their
last-seen time; a peer unseen for ~10 s is "disconnected". Drives the lobby's
player list, connection dots, and mid-match drop detection.

## Connecting UX (state machine, never a dead screen)

1. **Live Match → Host or Join.**
2. **Host:** show a large code + QR and "Waiting for players…" with a live player
   list (presence). Host gets **Start** (enabled once ≥1 opponent is present).
3. **Join:** scan QR or type the code → "Connecting…" → "Connected to <name>" →
   waiting room.
4. **Waiting room:** player chips with per-player colour + presence dots.
5. **Synced start:** host broadcasts `start` with an absolute `at` timestamp; all
   devices run a 3·2·1 countdown and begin together.
6. **Resilience:** a dropped peer shows "reconnecting…"; rejoin is clean.

## Formats

- **Blind speed race (flagship).** Both play the *same* board at the same time;
  you see only the opponent's score climbing beside yours. Same board (shared
  `seed`) + synced start; broadcast a running `score` snapshot. Tense, drop
  tolerant, reuses the single-player game loop almost unchanged.
- **Async turn-based challenge (secondary, cheap).** Essentially the existing
  share-a-board plus a `result` exchange: each plays the shared board whenever,
  compare final scores. Falls out of the same machinery for little extra work.
- **Collaborative co-op (deferred).** One shared board, words found by either
  count once. Needs real-time shared, de-duplicated state — best served by
  p2panda's append-only log sync (so a returning peer rebuilds the set). More
  work and a different game feel; not now.

## Drops, persistence & resume

- **Transient blip (app alive):** iroh reconnects itself (this is why
  `initAndroid` hands over the `ConnectivityManager`). You keep playing locally;
  on reconnect your next `score` snapshot heals the opponent's stale number.
- **App killed mid-match:** the game is deterministic from `seed` + your found
  words + an **absolute** `start-at`. Extend the existing in-progress-game save
  with the match context (code, mode, seed, start-at, your words/score,
  opponents' last-known name+score), rewritten on each found word. On relaunch:
  "Resume match" → restore, recompute remaining time from wall-clock (time away
  counts against you), re-init the node, re-join the topic, rebroadcast.
- **Opponent gone for good:** presence times out → "Opponent disconnected"; the
  timed race keeps running; their result is recorded provisional/incomplete
  ("left early") if they never return.
- No server, no authoritative state, no event-log replication for the speed race
  — snapshots plus a reconciled end result suffice.

## Scores & records

- **During play:** running `score` is ephemeral.
- **At end:** each peer broadcasts `result` (final score + word list), retried
  until acked. The opponent's app **validates those words against the shared board
  + dictionary** — the fairness check, since p2p has no referee. Mark the result
  confirmed once the opponent's `result` arrives, else "unconfirmed (offline)".
- **Persist:** a match-history record (Room) — code, timestamp, mode, seed,
  participants (id/name/final score), winner, your words. Surface as a "Versus"
  section in high scores plus a local win/loss tally per opponent name.

## Build order

1. **Identity + presence** — display name, heartbeat, lobby player list with dots.
2. **Connecting UX** — host code + QR, join (scan/type), waiting room, synced
   countdown start.
3. **Shared board** — host broadcasts `seed`; both generate the identical grid.
4. **Blind speed race** — opponent-score HUD; broadcast running score.
5. **Results** — end-of-match `result` exchange + validation + match history.
6. *(Later)* async turn-based mode; nearby auto-discovery; collaborative co-op.

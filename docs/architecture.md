# Architecture

One Gradle module, `:app`, package `com.github.kusl.matchthreekotlin`. The game rules are plain
Kotlin with no Android types, so they run in fast JVM tests and in the autoplay search.

## Layers

```
MainActivity ── AppRoot (back stack) ── HomeScreen / LevelSelectScreen / GameRoute / SettingsScreen / HowToPlayScreen
                                              │
                                        GameViewModel ── plays frames, clock, hints, autoplay
                                              │
                  game/ (pure Kotlin) ── Game ── Rules ── Board, Rng
                                         │  └── LevelGenerator
                                         ├── BestMoveFinder (hints, move ranking)
                                         └── AutoPlayer (search with save states)
AppContainer ── ProgressRepository (DataStore JSON) ── SoundPlayer (synthesised SoundPool)
```

| Package | Contents |
|---|---|
| `game` | `Board` (flat primitive arrays), `Rng` (SplitMix64), `Rules` (scan, explode, cascade, resolve, special combos, rotate), `Game` (state, moves, end of move, sugar crush, shuffle), `LevelGenerator`, `BestMoveFinder`, `AutoPlayer` |
| `data` | `Progress` (levels, stars and settings in one serializable class) and its DataStore repository |
| `ui` | Compose screens, `BoardView` (one Canvas), the theme skins, `SoundPlayer` |

## The engine

A port of `game_view_model.dart`, `best_move_finder.dart` and `level_generator.dart` from the
Flutter game. The rules exist once, in `Rules`: the real game and the hint solver call the same
`scan`, `explode`, `cascade` and `resolve` and differ only in where refill tiles come from (the
game's generator, or blanks for the hint). So a hint or an autoplay line can't disagree with what
the board then does.

A board is six primitive arrays indexed `row * cols + col`: colour, kind, frozen, crate health,
tile id and jelly. Tile ids are unique within a game and let the UI animate a tile from one cell
to another. A `Game` is those arrays plus a few counters and a seeded `Rng` whose whole state is
one `Long`, so `Game.copy()` is a complete save state that costs a few hundred bytes.

Moves are instant. `trySwap` and `tryRotate` take an optional `FrameSink` and report the board
after each step (swap, clear, fall, blast, shuffle, sugar crush...). The view model shows those
frames one after another, pausing for each animation.

### Changes from the Flutter rules

Kept identical where it matters for play: chapter and difficulty curve, goals, obstacle layouts,
star thresholds, scoring (50 per tile, 60 per tile for special combos, 500 and 80 in the sugar
crush), which tile becomes the special, and what each special combination clears. Fixed along the
way:

- Crates and colour bombs have no colour, so three crates in a line no longer "match".
- The combo counter is reset at the start of every move, including special-combo swaps, which
  used to inherit the previous move's count.
- A new board with no possible move is reshuffled before the first move (the Flutter game could
  deal a stuck board).
- Refills are deterministic for a given seed, which the save states rely on. Each new game or
  restart gets a fresh random seed, so play is as varied as before.

## Autoplay

`AutoPlayer.solve` is improved limited discrepancy search (Korf 1996) over full game copies:

- At each position, `BestMoveFinder.rankSwaps(directional = true)` ranks every accepted swap.
  Special-combo pairs are ranked in both directions, because the blast centres on where the first
  tile lands. The top three are candidates. The second costs one "detour", the third two.
- Pass *k* explores exactly the lines that spend *k* detours before the game ends. Pass 0 is the
  greedy line. Inside a pass, the greedy child is explored first, so detours late in the game are
  tried before early ones: the search rewinds a little before it rewinds a lot.
- A branch is pruned when it can't spend its remaining detours in the moves left. If a pass reaches
  no leaf at all, larger passes can't either, and the search stops: the tree is exhausted.
- The budget is positions and wall-clock time (Settings → Autoplay). The best line is kept by
  (won, goal fraction, score), so an exhausted or timed-out search still plays the closest line.
- Timed levels have 999 moves; the search caps them at 60.

The search runs on `Dispatchers.Default` against a copy of the game. Every 50 ms it reports the
position it is looking at, which the screen draws with animation off. When it returns, the view
model replays the chosen moves on the real game, which still equals the copy, at 0.2× the normal
animation time with sound and haptics off. Stopping cancels the coroutine; the search notices
through `shouldStop` and moves already replayed stay.

## Screen and input

`BoardView` is a single `Canvas`. Tile positions, in cells, are `Animatable`s keyed by tile id,
so a frame only animates the tiles that moved: new tiles fall from above their column, cleared
tiles shrink away, and striped, wrapped and colour-bomb tiles leave a beam or ring effect. Emoji
are measured once per size with a `TextMeasurer`. Input is one `pointerInput` that reports taps,
swipes and (in twist mode) drags in cell units to the view model.

Navigation is a five-screen back stack saved with `rememberSaveable`. The game screen handles back
itself, to confirm leaving a game in progress.

## Data

`Progress` is one JSON file written by Jetpack DataStore (`files/datastore/progress.json`).
Reading is lenient: missing fields take their defaults, unknown fields and enum values are ignored,
and a damaged file is replaced with defaults instead of crashing. `disableTimedChallenges`
defaults to true.

## Build and AGP 10 readiness

- Gradle 9.9.3 wrapper, AGP 9.5.3 with built-in Kotlin, Kotlin 2.5.0, configuration cache and
  build cache on; the same versions as kusl/seal.
- No `org.jetbrains.kotlin.android`, no kapt or KSP, no legacy variant API, and none of the AGP 9
  opt-out flags that AGP 10 removes.
- `compileSdk` uses the new DSL with the 37.1 minor level (Compose 1.13 requires it); `targetSdk`
  is 37 and `minSdk` 26.
- Version code and name are set through `androidComponents.onVariants`.
- R8 with resource shrinking; obfuscation off so stack traces stay readable.
- Icons are vector drawables, not the discontinued `material-icons-extended` library. Sounds are
  synthesised at first launch, so the APK has no audio assets.

## Tests

| Test | Covers |
|---|---|
| `RulesTest` | Matches, invalid swaps, striped, wrapped and bomb creation, row blasts, bomb and stripe combos, crates, ice, jelly, sugar crush, losing, twist and its limiter |
| `AutoPlayerTest` | Wins levels 1–10 with exact replays, beats a board the greedy line loses, falls back to the closest line, stops on request, reports progress, deterministic copies, the hint, 300-move random play in zen and twist |
| `LevelGeneratorTest` | Intro levels, timed levels only when enabled, bosses and rewards, jelly layout, obstacle bounds, prestige wrap, every new board playable |
| `ProgressTest` | Defaults (timed challenges off), lenient JSON, level completion, autoplay badges, palette padding |
| `ScreensTest` (Robolectric) | Autoplay button left of restart, the stop state and search text, no autoplay in zen, "let autoplay try" after a loss, home buttons |

Run them with `./gradlew testDebugUnitTest`. Both workflows run them before building.

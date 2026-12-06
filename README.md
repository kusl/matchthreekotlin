# Match Three (Kotlin)

An offline match-3 puzzle game for Android, written in Kotlin and Jetpack Compose. It's a
ground-up rewrite of the Flutter game [sidhant947/Match3](https://github.com/sidhant947/Match3)
(via the kusl fork). It keeps the same levels, goals, specials and obstacles, and adds
**autoplay**: one button plays the current level for you, going back in time when a line fails.

- Application ID: `com.github.kusl.matchthreekotlin`
- Android 8.0 (API 26) and newer; targets Android 17 (API 37)
- No permissions at all: no internet, no ads, no tracking
- Signed APKs on GitHub Releases, for [Obtainium](https://github.com/ImranR98/Obtainium)

## Features

- **Adventure levels.** Endless procedurally generated levels in chapters of 25, each with one
  goal: collect a kind of tile, create specials, trigger combo cascades, clear frosting or reach a
  score. Striped, wrapped and colour-bomb specials and their combinations, crates, ice and
  frosting all work as before, and leftover moves become a bonus "sugar crush".
- **Autoplay.** The ⏩ button to the left of restart, on every level. See below.
- **Hints.** After 5 seconds the best move pulses, chosen by the same solver the Flutter fork used.
- **Game modes.** Time attack (60 seconds), Zen (no limits) and Twist (turn 2x2 clusters).
- **Timed challenges are off by default.** Every 5th level can have a 60-second timer instead of a
  move limit; turn it on under Settings if you want it.
- **Looks.** Ten colour themes, four emoji sets plus a custom palette, and your own crate and
  colour-bomb emoji.
- Phones, tablets, foldables and landscape all work, with no orientation lock.

## Autoplay

Tap ⏩ on a level and the game plays that level to the end:

1. **It thinks.** The solver saves the whole game before every move it tries, including the random
   generator that decides which tiles fall in. Candidate moves come from the hint solver's ranking.
   It first plays the best-ranked move every time. If that line runs out of moves, it rewinds and
   takes the second-best move once, trying late moves before early ones, then allows two detours,
   and so on. While it searches, the board shows the positions it is exploring, with counters for
   positions and rewinds.
2. **It plays.** The line it chose is replayed on the real board about five times faster than
   normal animations. Because the save states include the refill generator, the replay gives
   exactly the boards the solver saw.
3. **It reports.** The result screen says how many positions it explored, how many times it
   rewound, and the most moves it ever undid in one go. Levels it won show a 🤖 in the level list
   until you beat its stars yourself.

If no win turns up within the time limit (Quick 8 s, Normal 25 s, Thorough 90 s, under
Settings), it plays the line that got closest to the goal. Tap the button again to stop at any
time; moves already played stay played. The clock pauses while autoplay runs.

**Can it undo, try another move and still win?** Usually yes. Measured on the JVM with the unit
test harness:

| Boards | Best-ranked move every time | With rewinds |
|---|---|---|
| Levels 1–60, normal moves | 60 of 60 | 60 of 60 |
| 12 later levels × 3 boards, normal moves | 20 of 36 | 36 of 36 |
| Same boards, 60% of the moves | 4 of 36 | 31 of 36 |
| Same boards, 50% of the moves | 3 of 36 | 22 of 36 |

With very few moves (35%), most boards can't be won from the solver's top three choices at any
point, and it proves that by exhausting the search.

## Download

Releases are published on every push to `main`:
<https://github.com/kusl/matchthreekotlin/releases>

Each release has one APK, `matchthreekotlin-<version>.apk`, that runs on every device, and
`SHA256SUMS.txt`.

### Obtainium

1. Add an app with the source URL `https://github.com/kusl/matchthreekotlin`.
2. Optionally pin the signing certificate. Every release's notes show its SHA-256 fingerprint;
   compare it with the value Obtainium or Android shows before the first install. Every later
   release must have the same fingerprint.

Signing certificate SHA-256:
17:5C:D8:42:19:40:82:B5:36:63:BF:B6:D8:E0:EB:B6:56:CC:11:EF:C6:A6:B7:4E:E4:B1:92:4D:65:EC:07:F1
(175cd842194082b53663bfb6d8e0ebb656cc11efc6a6b74ee4b1924d65ec07f1)

## Build

You need JDK 21 or newer (CI uses Temurin 25) and the Android SDK with platform 37.1. Gradle and
AGP download everything else.

```bash
./gradlew testDebugUnitTest   # engine, solver and data tests, plus Robolectric screen tests
./gradlew assembleDebug       # debug APK in app/build/outputs/apk/debug/
./gradlew assembleRelease     # release APK, signed with the debug key unless KEYSTORE_FILE is set
```

Debug builds install as `com.github.kusl.matchthreekotlin.debug` ("Match Three Debug") next to
the release build.

### Release signing

`.github/workflows/release.yml` signs releases with these repository secrets:

| Secret | Purpose |
|---|---|
| `KEYSTORE_BASE64` | The keystore, base64-encoded (`base64 -w 0 release.jks`) |
| `STORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Alias of the key inside the keystore |
| `KEY_PASSWORD` | Password of that key |

The workflow checks the password and alias with `keytool` before building, so a wrong secret
fails early with a clear message. To sign locally, set `KEYSTORE_FILE`, `STORE_PASSWORD`,
`KEY_ALIAS` and `KEY_PASSWORD` in the environment before `./gradlew assembleRelease`.

### Versions

The version code is the number of whole minutes since the Unix epoch at build time; the version
name is the UTC build time, for example `2026.12.06.1430`. Local builds are version 1, "dev".

## CI

- `release.yml`: on every push to `main`, runs the unit tests, builds the signed release APK and
  publishes a full GitHub release with the APK and `SHA256SUMS.txt`.
- `pr-check.yml`: on pull requests to `main`, runs the tests and a release build without publishing.
- Dependabot proposes Gradle and GitHub Actions updates every week.

See [docs/architecture.md](docs/architecture.md) for how the code is organised.

## Credits and licence

Game design, levels and rules from [Match3](https://github.com/sidhant947/Match3) by sidhant947,
and the best-move hint from the kusl fork. Icons are [Material Icons](https://fonts.google.com/icons)
(Apache 2.0).

Licensed under the GNU General Public License v3.0, like the original; see [LICENSE](LICENSE).

# CLAUDE.md

Codekraker, a code-breaking game for Android ("Codebreaker" in English). See README.md for the user-facing overview.
The repo and folder are called `mastermind` (the user's name for it), but never call the app "Mastermind" (a trademark) or copy that game's look: the name, art and texts are our own.
Status: version 0.1.0 is built and tested on the JVM and the emulator. The user played it between the phone and the tablet on 2026-12-22 ("het werkt").

## Commands (always via the container, never a host JDK/SDK)
- `./dev test`: all unit tests. `./dev gradle :engine:test` runs the engine only.
- `./dev build`: debug APK. `./dev install`: install and launch the dev app (`...codekraker.debug`, "Codekraker (dev)").
- `./dev release` / `./dev install-release`: signed, R8-minified release (`io.github.kurtgeebelen.codekraker`). The key is in `signing/` (gitignored, never commit it or print the password).
- `./dev publish`: tests, builds and publishes the release APK as GitHub release `v<versionName>`, with that version's section of `CHANGELOG.md` as text. Only when the user asks; it needs a new versionCode/versionName, a CHANGELOG section, and everything committed and pushed.
- `./dev emulator start` + `./dev screenshot <file>`: visually verify UI changes, then read the PNG.
- Devices: test on the emulator (`ANDROID_SERIAL=emulator-5554`; the phone and the tablet are often connected too, so always set it). Two-phone play needs two real devices: the user's phone and tablet, over Wi-Fi adb, running the dev build. Only install a release on a device when asked, and never uninstall a release app (that deletes its data).
- Docker names: compose project `mastermind`, image `mastermind-dev`, volume `mastermind_home`, AVD `mastermind`.

## The game (asked by the user, 2026-12-21)
- One device sets the secret code, the other guesses. After each guess, the code maker answers with black pins (right colour, right place) and white pins (right colour, wrong place).
- The code maker chooses per game who places the pins: the app (at once, always right), or by hand as on a real board. The choice is remembered in the settings (`Settings.manual`).

Choices Claude made (2026-12-21; the user may still change them):
- A solo mode: the phone makes the code. Also what makes the app testable on the emulator.
- Three rule sets (`Preset`): EASY (4 pegs, 6 colours, no repeats, 10 rows), CLASSIC (4, 6, repeats, 10), HARD (5, 8, repeats, 12). The engine takes any `Rules(pegs 2..6, colors 2..9, repeats, rows 1..15)`.
- The host chooses the rules (from the menu) for the whole match, and before every game who makes the code (the other player is suggested).
- Manual pins are not checked while playing. After the game, both phones mark the rows with wrong pins in red (`Verdict.MISTAKES`). Wrong answers from the app itself, or a code that doesn't match its fingerprint, mean tampering (`Verdict.DISHONEST`).
- Points: the code maker gets one per guess, plus one if the code isn't cracked. The score runs over the match.
- In Dutch, the code is made of "kleuren" on "plaatsen", the answer pins are "pionnen" (the user's words); a guess is a "beurt".

## Two-phone play (how it works)
Same design as zeeslag:
- The host offers the game with NSD (service type `_codekraker._tcp`, TXT `id` = its player id, `v` = protocol version) and accepts TCP connections; the guest browses, resolves and connects.
- `SocketLink` carries one JSON message per line, plus an empty heartbeat line every 2 s; 8 s of silence counts as a dead connection.
- Both phones say hello on every connection. **Nothing else may be sent before the other's hello has arrived**: the reply to a hello repeats what the other phone lacks, in the right order (see `Match`, `Duel.resend`).
- After a drop, the host keeps offering, and the guest looks for the host's id again. The match is saved after every change (`files/match.json`), so it also continues after the app was killed ("Continue the game on two phones" in the menu).
- The code maker sends `Ready` with a SHA-256 commitment of `"codekraker|$salt|$code"`, and `Reveal` (code + salt) when the game is over. The breaker's phone checks both.
- Android 17: `ACCESS_LOCAL_NETWORK` ("Nearby devices") is asked for in the menu before starting or joining (Android 17+ only); the manifest declares it with INTERNET.
- The emulator can't take part (its own virtual network): test on the phone and the tablet.

## Architecture rules
- `:engine` is pure Kotlin/JVM: no Android imports. All game rules live here, as immutable state plus pure functions, tested exhaustively on the JVM.
- `:app` only draws engine state and turns taps into engine calls.
- All randomness comes from a seed and our own `Rng` (SplitMix64). Tests pin the generator and the code per seed, so saved games still load after an update.
- Every user-visible string is in `res/values/strings.xml` (English) and `res/values-nl/strings.xml` (Dutch).

## Engine (`engine/src/main/kotlin/.../engine/`)
- `Rules`, `Preset`; `Code` (colour indexes from 0, written as digits from 1: `"1123"`), `Code.random(rules, rng)`, `Code.all(rules)`.
- `Feedback(black, white)`, `Feedback.of(secret, guess)`. `Board(rules, rows)`: `plus(guess, feedback)`, `isCracked`, `isOver`, `wrongRows(secret)`, `makerPoints`.
- `Entry`: a guess or code being put together (slots, cursor, `put`, `tap`, `erase`, `canPut` for the no-repeat rule). `PinEntry`: the maker's pins by hand (tap cycles empty → black → white).
- `SoloGame`: rules, seed, secret, board. `toJson`/`fromJson` save the seed and guesses and replay them.
- `Settings`: preset, manual, playerId.
- `Protocol`: the messages (`Hello`, `Busy`, `NewGame`, `Ready`, `Guess`, `Answer`, `Reveal`, `Bye`), `encode`/`decode`, `commitment`.
- `Duel`: one game between two phones, seen from one (`part` MAKER or BREAKER). `setCode`, `guess`, `answer`, `receive`, `resend(theirRows)`; each returns a `Step` with the messages to send. `verdict` and `wrongRows` once it is over. Impossible messages throw `ProtocolException`.
- `Match`: the series of games with one opponent: `hello()`, `accepts(hello)`, `receive`, `newGame(id, hostMakes)` (host only), `score`. `toJson`/`fromJson` replay the current game.
- Tests: `TestHelpers.kt` (`code("1234")`, `fb("2b1w")`, `board(...)`), `TwoPhones` (a match over JSON, with drops, restarts and tampering), random and chaos tests in `DuelTest`.

## App (`app/src/main/kotlin/.../codekraker/`)
- `GameViewModel`: settings, the solo game (screens MENU and SOLO), the guess being entered. Saves after every guess.
- `DuelViewModel`: two-phone play. Runs a `Match` over the current `Link`, reconnects by itself, saves after every change. Phases HOSTING → PLAYING (host), JOINING → PLAYING (guest); `problem` says why play stopped. Holds the code or guess being entered (`entry`) and the pins being placed (`pins`), kept across reconnects.
- `net/`: `Link`, `SocketLink`, `Network`, `NsdNetwork` (copied from zeeslag). Tests use `FakeNetwork` and `MemoryLink` (in `app/src/test`).
- `Store`/`JsonFileStore`: `files/game.json`, `files/settings.json`, `files/match.json`.
- `ui/BoardLayout.kt`: pure geometry of the board (rows, pegs, pins, secret, taps), unit-tested on the JVM. `ui/CodeBoard.kt` draws it on a Canvas.
- `ui/Pegs.kt` (pegs, palette, guess controls, pin pad), `ui/Common.kt` (`PlayLayout`: board beside the controls in landscape, above them in portrait; status texts), `ui/MenuScreen.kt`, `ui/SoloScreen.kt`, `ui/DuelScreens.kt`, `ui/Bar.kt`, `ui/theme/Theme.kt` (`WoodColors`: all colours).
- UI tests find nodes by test tags:
  - menu: `title`, `continue`, `continueDuel`, `preset-EASY`, `preset-CLASSIC`, `preset-HARD`, `newGame`, `confirmNewGame`, `hostGame`, `joinGame`;
  - playing: `status`, `board`, `color-<i>`, `slot-<i>`, `erase`, `guess`, `menu`, `newGame`, `gameOver`, `playAgain`, `banner`;
  - two-phone: `hostName`, `offer`, `noGameHint`, `cancel`, `waitingGame`, `score`, `makerMe`, `makerThem`, `codeRow`, `random`, `manual-false`, `manual-true`, `ready`, `pin-<i>`, `answer`, `leave`, `confirmLeave`, `gameOver`, `verdict`, `gameOverOk`, `problem`, `problemOk`.
- UI tests run as Android 17 under Robolectric: grant `android.permission.ACCESS_LOCAL_NETWORK` first (see `DuelScreensTest`).

# Codekraker / Codebreaker

An ad-free code-breaking game for Android: one player makes a secret code of
coloured pegs, the other cracks it. After every guess, the code maker answers
with pins: a **black pin** for a right colour in the right place, a **white pin**
for a right colour in a wrong place. Play alone against the phone, or against a
friend on a second phone or tablet. Dutch and English.

- **Rules:** three rule sets. *Easy*: 4 pegs, 6 colours, every colour at most once, 10 guesses. *Classic*: 4 pegs, 6 colours, a colour may come back, 10 guesses. *Hard*: 5 pegs, 8 colours, a colour may come back, 12 guesses.
- **Alone:** the phone makes a secret code and answers your guesses.
- **Against a friend:** each on your own phone or tablet, on the same Wi-Fi (or one phone's hotspot), without a server. One phone starts a game and chooses the rules; the other finds it in a list and joins. Before every game, the phone that started chooses who makes the code.
- **Who places the pins:** the code maker chooses, for every game. *The app* answers every guess at once and never makes a mistake. *Me* is as on a real board: the code maker looks at the guess and places the black and white pins by hand. Mistakes are not pointed out during the game; afterwards, both phones mark the rows where the pins were wrong in red.
- **Honest play:** the secret code stays on the code maker's phone. Before the game, that phone sends only a fingerprint of the code (a SHA-256 hash); after the game, it shows the code, and the other phone checks it against the fingerprint and every answer.
- **Points:** the code maker gets a point for every guess, plus one more if the code isn't cracked. Over a series of games, the score is kept.
- **Continues by itself:** a dropped connection comes back by itself, and a game can be continued after the app was closed.
- **Minimum Android version:** 8.0 (API 26). **Target:** Android 17 (API 37).
- **Private:** no ads, no tracking, no data collection. The app has the INTERNET permission only because Android requires it for any network connection, even to a phone in the same room. From Android 17 it also asks for "Nearby devices", Android's permission for the local network. It uses both only for two-phone play, to find the other phone on your local network (with mDNS, like printers and speakers) and talk to it directly. It never connects to the internet, and alone it uses no network at all.
- **Free software:** GPL-3.0-or-later (see [License](#license)).

The game is our own take on the classic pencil-and-paper code-breaking game
("Bulls and Cows"); the name, art and texts are our own.

## Project layout

| Path | What |
|---|---|
| `engine/` | Pure Kotlin game logic (codes, answers, the board, the messages between two phones). No Android dependencies; unit-tested on the JVM. |
| `app/` | Android app: Jetpack Compose UI on top of the engine. |
| `docker/` | Dev image (JDK 21, Android SDK 37, emulator) and the USB udev rule. |
| `dev` | Entry-point script; every tool runs inside the container. |
| `gradle/libs.versions.toml` | All dependency and plugin versions in one place. |

## Development environment

The only host requirements are Docker (with your user in the `docker` group) and,
for the emulator, KVM. The first `./dev` call builds the image (a few GB).

```bash
./dev test                 # run all unit tests
./dev build                # build the debug APK -> app/build/outputs/apk/debug/app-debug.apk
./dev install              # build, install and start the dev app on the connected phone/emulator
./dev install-release      # build, install, precompile and start the release app
./dev publish              # test, build and publish the release APK as a GitHub release
./dev adb devices          # any adb command
./dev shell                # a shell inside the container
./dev gradle <tasks>       # any Gradle task
```

The container keeps running in the background, so the Gradle daemon stays warm
between commands. It persists its home directory (Gradle cache, adb keys,
emulator) in the `mastermind_home` Docker volume. Stop it with `./dev down`.

### Release and dev builds

There are two versions of the app, and they can be installed side by side:

| | Release | Dev (debug) |
|---|---|---|
| Name on the phone | Codekraker / Codebreaker | Codekraker (dev) / Codebreaker (dev) |
| App ID | `io.github.kurtgeebelen.codekraker` | `io.github.kurtgeebelen.codekraker.debug` |
| Build | `./dev release` → `app/build/outputs/apk/release/` | `./dev build` |
| Install | `./dev install-release` | `./dev install` |
| Size / speed | small, optimized by R8 | larger, slower, debuggable |

The release is signed with the key in `signing/` (`release.jks` plus
`keystore.properties` with its password). That folder is **not in git**.
**Back it up somewhere safe** (a password manager or a USB stick). Android only
installs an update over the release app if it is signed with the same key.
Without the key, the only way to update is to uninstall, which loses the saved
games.

To install on one device when several are connected, set `ANDROID_SERIAL`,
e.g. `ANDROID_SERIAL=<phone-ip>:<port> ./dev install-release`.

### Publishing a release on GitHub

Others install the app from the APK on the
[Releases page](https://github.com/kurtgeebelen/mastermind/releases); each release
explains how, in English and Dutch. To publish a new version:

1. Raise `versionCode` (by one) and `versionName` in `app/build.gradle.kts`.
2. Add a `## <versionName>` section to `CHANGELOG.md`, describing what changed. It becomes the text of the release.
3. Commit and push.
4. Run `./dev publish`.

`./dev publish` runs all tests and builds the signed release APK. It then tags the
commit `v<versionName>` and creates the GitHub release with the APK
(`codekraker-<versionName>.apk`) and its checksums. It refuses to run with
uncommitted or unpushed changes, or when the version already has a release. It
needs the [GitHub CLI](https://cli.github.com/) on the host, logged in with
`gh auth login`.

The APK is signed with the same key as `./dev install-release`. So a phone can
update from either one to a newer version of the other, without losing its
games.

### Running on your phone

First, enable developer options on the phone: *Settings → About phone → tap "Build number" 7 times*.

**Over USB:**
1. On the phone, turn on *Developer options → USB debugging*.
2. One-time host setup, so adb in the container can access the USB device as your user:
   ```bash
   sudo cp docker/51-android.rules /etc/udev/rules.d/
   sudo udevadm control --reload-rules && sudo udevadm trigger
   ```
3. Plug the phone in, run `./dev adb devices`, and accept the "Allow USB debugging?" prompt on the phone.
4. Run `./dev install`.

**Over Wi-Fi** (no udev rule needed; the phone and PC must be on the same network):
1. On the phone, turn on *Developer options → Wireless debugging*.
2. Tap *Pair device with pairing code*, then run `./dev adb pair <ip>:<pair-port>` and enter the code.
3. Run `./dev adb connect <ip>:<port>`, using the port shown on the Wireless debugging screen (not the pairing port).
4. Run `./dev install`.

Two-phone play needs two real devices on the same Wi-Fi: the emulator can't take
part, because it sits on its own virtual network. Connect both: `./dev install`
installs on every connected device, or on one with `ANDROID_SERIAL=<ip>:<port>`.

### Emulator (headless, in Docker)

```bash
./dev emulator start       # boots an Android 17 Pixel-sized emulator, no window
./dev install
./dev screenshot shot.png  # look at the result
./dev emulator stop
```

To see the emulator or your phone screen live on the desktop, install
[scrcpy](https://github.com/Genymobile/scrcpy) on the host and point it at the
container's adb server with `ADB_SERVER_SOCKET=tcp:localhost:5037 scrcpy`.

### Android Studio (optional)

You can open the project in a native Android Studio install for the layout
previews and the debugger. Studio uses its own SDK and JDK, so it doesn't conflict
with the container. Stop the container (`./dev down`) first if Studio's adb
needs the phone, because only one adb server can own the USB device at a time.

## License

Copyright (C) 2026 Kurt Geebelen

This program is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later
version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY
WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
PARTICULAR PURPOSE. See the GNU General Public License for more details.

You should have received a copy of the GNU General Public License along with
this program, in the file [LICENSE](LICENSE). If not, see
<https://www.gnu.org/licenses/>.

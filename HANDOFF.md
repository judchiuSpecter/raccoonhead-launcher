# Handoff — Raccoonhead Launcher

Status snapshot for picking this up on another machine / session. Written 2026-12-19.

## What this is

A Niagara-Launcher-style Android launcher (single alphabetical app list, alphabet
scrubber, inline folders, pop-up shortcuts/search) with one deliberate upgrade:
**unlimited widgets** (stack or pager layout) instead of Niagara's one-widget limit.

- Package: `com.raccoonhead.launcher`
- App label: "Raccoonhead Launcher" (originally prototyped under the name "Cascade
  Launcher" — fully renamed, no leftover references)
- Kotlin + Jetpack Compose, Material 3, single module, min SDK 26 / target+compile SDK 34
- No database/DataStore — `SharedPreferences` + JSON (`org.json`) via `LauncherPrefs`,
  exposed as `StateFlow`s
- Full feature rundown and build instructions: see `README.md` in this same repo.

## Build status: GREEN

```bash
export JAVA_HOME=~/tools/jdk17 ANDROID_HOME=~/Android/Sdk
cd raccoonhead-launcher
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Last run: `BUILD SUCCESSFUL`. Unit tests (`FuzzyAndHomeListTest`) pass. Output APK at
`app/build/outputs/apk/debug/app-debug.apk` (not committed — gitignored; rebuild it,
or see "Artifacts" below for a copy location on the original dev machine).

Two harmless deprecation warnings remain (not blocking, listed as a nice-to-have):
- `Icons.Filled.ArrowBack` in `ui/SettingsScreen.kt:100` → should use
  `Icons.AutoMirrored.Filled.ArrowBack`
- One `updateAppWidgetSize(Bundle, Int, Int, Int, Int)` overload in
  `widgets/WidgetHostManager.kt:69` is deprecated on newer APIs (kept for back-compat
  below API 31; there's already a SizeF-based branch for API 31+ alongside it).

## Runtime testing status: PARTIAL

- **Emulator (Android 14, x86_64, local AVD `cascade_test`)**: app installs, registers
  as a selectable Home app, and the home screen renders correctly — multi-widget stack,
  app list with icons/labels, alphabet bar, search pill all visible and correctly
  colored (fixed a real black-text-on-dark-wallpaper bug found here — see
  `ui/Theme.kt`'s `LocalContentColor` provider and the `contentColor` params added to
  several `Surface(...)` calls in `HomeScreen.kt` / `WidgetSection.kt` / `AppRow.kt` /
  `SearchOverlay.kt`).
- Deeper interactive tap-through (widget picker, settings toggles, folder create/rename,
  gesture dispatch) was **not** verified on the emulator — the guest OS kept hitting
  unrelated first-boot Google Play Services / SystemUI ANRs that made it too flaky to
  drive reliably. Raccoonhead itself stayed at 0% CPU and never appeared in the ANR
  traces, so this looks like host/emulator overload, not an app bug — but it's still
  unverified, worth doing for real before calling this done.
- **Real device (Samsung S21, Tailscale IP `100.78.2.18`)**: this is the "going local"
  path the user is trying next (see below). Not yet connected as of this handoff.

## Blocked: ADB wireless pairing over Tailscale

Goal was to `adb pair`/`adb connect` to the S21 over Tailscale to drive it directly from
this dev machine, instead of fighting the flaky emulator. **This did not work** after
~6 attempts with fresh pairing codes; user is now trying a different approach (local —
presumably pairing from a machine on the same LAN as the phone, or just testing
on-device without remote driving). Recording findings in case it's worth retrying:

- `tailscale status` / `tailscale ping` confirm the phone (`judsons-s21`,
  `100.78.2.18`) and this machine are mutually reachable, often with a **direct**
  (non-DERP) connection.
- The *pairing* port (shown under "Pair device with pairing code" in Developer options
  → Wireless debugging) was reachable over plain TCP (`/dev/tcp` probe succeeded) right
  before each attempt.
- Every `adb pair <ip>:<port> <code>` attempt — including ones fired within ~1 second of
  a freshly-displayed code, and one done right after toggling Wireless debugging
  off/on to clear state — failed identically:
  ```
  error: protocol fault (couldn't read status message): Success
  ```
- `ADB_TRACE=all` traces (saved under `/tmp/opencode/adb_pair_trace*.log` on the original
  machine, not committed here) show the local `adb` server connects fine, sends the
  `host:pair:<code>:<ip>:<port>` request, gets `OKAY` from its own daemon, but then the
  actual TLS pairing handshake to the phone comes back `FAIL` consistently in ~250–280ms
  — too fast/consistent to be a code-expiry race, and it repeated after a full
  Wireless-debugging toggle reset, which usually clears stuck pairing state.
- Working theory not yet confirmed: Tailscale's `tailscale0` interface reports
  `mtu 1280`, confirmed by a failed `ping -M do -s 1472` (needs fragmentation) vs. a
  successful `-s 1252`. ADB's pairing handshake is TLS over a raw TCP socket with no
  obvious PMTU handling path through Tailscale's WireGuard tunnel; an MTU/fragmentation
  mismatch during the TLS handshake is a plausible explanation for a fast, consistent
  handshake failure, but this was **not proven** — ran out of pairing-code attempts
  before testing with `ip link set tailscale0 mtu <lower>` or a loopback/local-LAN
  pairing to isolate Tailscale as the variable.
- Next things to try if revisiting this path: (a) pair over the same LAN (no Tailscale)
  to confirm adb pairing works at all between these two devices, isolating Tailscale as
  the suspect; (b) if LAN pairing works, retry over Tailscale with a reduced MTU or with
  `tailscale up --netfilter-mode=off` / direct connection forced; (c) try `scrcpy`'s
  bundled adb or a newer/older `platform-tools` build in case this is a specific
  `1.0.41`/`37.0.3` regression; (d) as a fallback with no pairing at all, enable
  "USB debugging" + a real USB cable, or run `adb tcpip 5555` once over USB and then
  `adb connect` over Tailscale afterward (that path only needs TCP, not the TLS pairing
  handshake, so it would sidestep the issue entirely if it's TLS/MTU-specific).

## Toolchain (if rebuilding on a fresh machine)

Nothing is assumed pre-installed; here's what was set up from scratch originally:

- Temurin JDK 17 → `~/tools/jdk17`
- Android cmdline-tools + SDK → `~/Android/Sdk`
  - `platforms;android-34`, `build-tools;34.0.0`, `platform-tools`
  - (for emulator testing only) `system-images;android-34;google_apis;x86_64`, `emulator`
- Gradle 8.7 → `~/tools/gradle-8.7` (used once to generate the `./gradlew` wrapper
  already committed in this repo; after that, just use `./gradlew`)
- `local.properties` (gitignored) needs: `sdk.dir=/absolute/path/to/Android/Sdk`

Env vars needed for every Gradle invocation:
```bash
export JAVA_HOME=~/tools/jdk17
export ANDROID_HOME=~/Android/Sdk
```

Emulator (optional, only needed for the flaky-but-working visual smoke test):
```bash
~/Android/Sdk/emulator/emulator -avd cascade_test -no-window -no-audio \
  -gpu swiftshader_indirect -memory 2048 -cores 4
```
Give it several minutes to boot before trusting ANRs as app bugs — first boot on a
constrained host is very slow and SystemUI/GMS ANRs during that window are normal.

## Artifacts

- Full source: this repo.
- A pre-built debug APK existed on the original dev machine at
  `~/raccoonhead-launcher/raccoonhead-debug.apk` and `~/Desktop/raccoonhead-debug.apk`
  (9.4 MB) — **not committed** (gitignored, and binary artifacts don't belong in git
  history for an actively-developed app). Rebuild with the command above if needed.

## Suggested next steps

1. Resolve real-device testing (local/USB path per user's current attempt, or revisit
   the Tailscale ADB pairing issue above).
2. Full interactive pass on a real device: default-launcher flow, add 2+ widgets (mix of
   built-in and system AppWidgets) in both stack and pager mode, resize/reorder/delete,
   long-press app popup (favorite/folder/hide/shortcuts/uninstall/app-info), folder
   create/rename/expand, alphabet scrubber drag, search overlay + web fallback, every
   Settings toggle, notification-listener permission + dots/previews, all three gestures
   (swipe down/up, double-tap).
3. Clean up the two remaining deprecation warnings noted above.
4. Decide on a release signing config / Play Store listing if this is meant to go beyond
   personal use (currently debug-signed only).

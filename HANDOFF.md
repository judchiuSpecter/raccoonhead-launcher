# Handoff — Raccoonhead Launcher

Status snapshot for picking this up on another machine / session. Written 2026-12-19,
updated 2026-12-20.

## ACTIVE TASK: battery drain investigation (not yet fixed)

User reported the launcher seems to use more battery than expected. Root-caused this in
the 2026-12-20 session; **no code has been changed yet** — this is next up.

### Root cause

The launcher `Activity` (`MainActivity`) is never destroyed when the user leaves the
home screen for another app — Android just calls `onStop()`/`onStart()`, since the
launcher Activity's Compose content stays alive in memory the whole time (as expected
for a launcher — it has to resume instantly). The problem: several `LaunchedEffect`
background loops inside widget composables are **not gated on home-screen visibility**,
so they keep running (and waking the CPU) even while some other app is in the
foreground and the home screen is completely hidden. Found in
`app/src/main/java/com/raccoonhead/launcher/widgets/BuiltinWidgets.kt`:

1. **`ClockWidget`** (`BuiltinWidgets.kt` ~line 96-103): `LaunchedEffect(style) { while (true) { ...; delay(...) } }`
   ticks every **15s** for digital/date style, every **1s** for analog style — unconditionally,
   regardless of whether the home screen is visible. The 1s analog tick is the worse one.
2. **`NowPlayingWidget`** (`BuiltinWidgets.kt` ~line 412-427): has a correct event-driven
   `MediaSessionManager.OnActiveSessionsChangedListener` in a `DisposableEffect` *and*,
   redundantly, a separate `LaunchedEffect(Unit) { while (true) { delay(3000); refresh() } }`
   polling loop that duplicates it for no real benefit — this is pure waste, not gated on
   visibility either.
3. More generally: **no widget composable checks `env.homeVisible`** (the existing
   `StateFlow`/state already used elsewhere, e.g. `HomeScreen.kt`'s
   `DisposableEffect(screen, env.showSearch.value) { env.homeVisible.value = ... }`) before
   running its loop. That flag already exists and is already correctly maintained — it's
   just not consulted by the widgets.

Confirmed NOT an issue (checked and are fine):
- `RaccoonheadNotificationListenerService` (`notifications/Notifications.kt`) — correctly
  event-driven (`onNotificationPosted`/`onNotificationRemoved`), no polling.
- `MainActivity`'s gesture dispatch and package-change `BroadcastReceiver` — event-driven,
  registered/unregistered in `onStart`/`onStop` correctly.
- `WeatherWidget` — one-shot fetch + 30-minute cache, not a loop.
- `BatteryWidget` — sticky broadcast receiver, event-driven, fine.
- `WidgetHostManager.start()/stop()` is correctly called from `onStart`/`onStop` in
  `MainActivity.kt`, so `AppWidgetHost.startListening()/stopListening()` (which governs
  *system* AppWidget RemoteViews updates) is already lifecycle-correct. The bug is only in
  the **built-in** widgets' own Compose loops.

### Fix plan (agreed direction, not yet applied)

- Gate `ClockWidget`'s loop (and ideally `AnalogClock`'s implicit need for 1s ticks) on
  `env.homeVisible` (or equivalent passed-down visibility signal) so it stops ticking
  entirely while another app is foregrounded. Consider: digital/date can likely stay on a
  longer interval (15s) even when visible since seconds aren't shown; analog needs 1s but
  **only while visible**.
- Delete the redundant 3-second polling loop in `NowPlayingWidget` entirely — the
  `OnActiveSessionsChangedListener` already pushes updates on change; polling adds no
  value and wakes the CPU every 3s continuously while the home screen is open (and
  currently even when it's not).
- Need to thread a "home visible" boolean down into `BuiltinWidgetContent(...)` /
  `WidgetCard` (currently called from `WidgetSection.kt`) — likely as a new parameter
  reading `env.homeVisible.collectAsState()` (or passing the `State<Boolean>` down), since
  `BuiltinWidgets.kt` composables don't currently receive `env` or any visibility signal at
  all, only `prefs` and callbacks. Check call sites in `ui/WidgetSection.kt` (`WidgetCard` →
  `BuiltinWidgetContent`) and `ui/HomeScreen.kt` (owns `env`).
- After fixing, rebuild (`./gradlew :app:assembleDebug :app:testDebugUnitTest`) and ideally
  verify the fix empirically (e.g. `adb shell dumpsys batterystats` or just watching
  `adb shell top` show the launcher process truly idle at 0% CPU a few seconds after
  pressing Home-then-another-app, vs. before the fix periodically waking up every 1-15s).

### Possibly worth a second pass (not yet investigated in depth)

- Recomposition cost of the whole `WidgetSection`/`HomeScreen` tree on every prefs change
  (StateFlow-driven) wasn't profiled — likely fine since changes are infrequent (settings
  edits), but worth a glance with Compose's recomposition counts/layout inspector if the
  above fix doesn't fully resolve the perceived battery issue.
- No systrace/batterystats profiling was actually run against the app yet — all
  conclusions above are from static code reading, not measured. If the fix doesn't match
  observed behavior, profiling on a real device would be the next step.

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

**Update 2026-12-20 — dug further, user then deprioritized this (see "ACTIVE TASK"
above for what's being worked on instead).** The persistent adb trace log at
`/tmp/adb.1000.log` on the dev machine (not committed; survives across `adb
kill-server`/`start-server` cycles, grows over time — grep it for `pair|tls|handshake`
rather than re-running `ADB_TRACE=all` each time) showed the pairing failures are NOT
uniform — there are three distinct errors across the ~6 attempts, correlated by
timestamp/port in the log:
1. First 2 attempts (port 44485): handshake completed, then
   `tls_connection.cpp:290 Post-handshake SSL_peek failed [SSLV3_ALERT_CERTIFICATE_UNKNOWN]`
   — phone's TLS stack actively rejects something right after the handshake finishes.
2. Next 3 attempts (same port, same session): `tls_connection.cpp:278 Handshake failed
   in SSL_accept/SSL_connect [invalid library (0)]` + `pairing_connection.cpp:197 Failed
   to handshake with the peer` — handshake itself gets cut off mid-flight (truncated/
   corrupted TLS record symptom).
3. Later attempts (fresh codes, new ports each time): plain `Connection refused` —
   these are just stale/expired pairing dialogs, not the real bug, don't read into them.
Failures 1 and 2 are the real signal: both happen *during or immediately after* the TLS
handshake, before the SPAKE2 password/code exchange even starts (confirmed by reading
`pairing_connection.cpp` / `pairing_client.cpp` from the AOSP source — the code exchange
is a separate, later step; a wrong/expired code would fail *there*, not in the TLS
layer). That rules out "bad code" or "dialog expired" as the cause of 1 and 2.

Leading theory, NOT yet proven: `tailscale0` on the dev machine reports `mtu 1280`
(`ip link show tailscale0`), and a local `ping -M do -s 1472` (don't-fragment, needs a
1500-byte path) to the phone's Tailscale IP fails while `-s 1252` succeeds — so there's a
real, confirmed MTU ceiling on this path. The Tailscale connection to the phone also
negotiates over **IPv6** (`tailscale status` showed `direct [240b:...]:port`, a
link-local-looking v6 address, not the 100.x.x.x v4 one) — IPv6 relies on Path MTU
Discovery (sender-side packet shrinking triggered by ICMPv6 "Packet Too Big" replies)
rather than in-network fragmentation, and if anything on the path (a Tailscale DERP
relay, a firewall, etc.) drops those ICMPv6 control messages, larger packets — like a
TLS handshake's Certificate message — can vanish silently instead of either succeeding
or cleanly failing. This fits the observed pattern (small stuff like ping/raw-TCP-connect/
early TLS bytes gets through fine; the fuller handshake does not) but **was never actually
tested** — ran out of pairing-code attempts before trying the obvious experiment:
`sudo ip link set dev tailscale0 mtu 1200` (or similar) immediately before a fresh pair
attempt. That's the single most promising next experiment if this gets revisited. Local-
LAN pairing (no Tailscale) as a control test was asked about but the phone wasn't on the
same LAN at the time, so that comparison still hasn't been done either.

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

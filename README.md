# Raccoonhead Launcher

A minimal, one-list Android launcher in the spirit of Niagara Launcher — with one big
change: **unlimited widgets**.

Niagara gives you exactly one widget slot at the top of the home screen. Raccoonhead keeps
everything else about that formula (single alphabetical app list, alphabet scrubber,
inline folders, pop-up app shortcuts, swipe gestures, fast search) but the widget area
is a flexible list you fully control:

- Add **as many app widgets as you want** — every widget installed on your phone appears
  in the picker, with the standard bind + configure flow.
- Add **built-in widgets** anyone can use: Clock (digital / analog / date), Calendar,
  Weather (Open-Meteo, needs location), Battery, Now Playing (needs notification
  access), and a sticky Note.
- **Stack** them vertically or switch to **Pager** mode and swipe sideways between them.
- **Resize each widget individually** (height slider + width ½ / ¾ / full), reorder with
  ↑ / ↓, show/hide its label, and remove it — long-press a built-in widget or tap the
  pencil icon above the widgets to enter edit mode.

## Everything else, just like Niagara

- One home screen: widgets on top, one continuous alphabetical app list below. No app
  drawer grid, no dock, no extra pages.
- **Alphabet scrollbar** on the right edge — drag the letters to scrub through the list,
  with a big letter bubble (tap a letter to jump with animation).
- **Favorites** pinned at the top of the list (★).
- **Folders that expand inline** in the list. Long-press an app → *Add to folder…* →
  new or existing folder. Long-press a folder to rename it, delete it, or move apps out.
- **Pop-up shortcuts** on long-press: app shortcuts (Camera → Photo/Video, Contacts →
  New…, etc. via `LauncherApps`), notification previews, favorite/hide/folder actions,
  app info, notification settings, uninstall.
- **Hidden apps** (long-press → Hide app; unhide in Settings).
- **Fast search** — fuzzy matching, recents, favorites, optional web-search fallback.
  Open it from the floating pill or by swiping up from the bottom edge.
- **Gestures** (configurable per gesture in Settings): swipe down on the widgets for
  notifications, swipe up for search, double-tap the widget area to lock the screen.
- **Notification dots** and previews when you grant notification access
  (Settings → Notifications). Also powers the Now Playing widget.
- Sort by **alphabetical** or **most used**, grayscale icons, left/centered list,
  adjustable text size, wallpaper-tinted themes with a readability dimmer you can disable.

## Build & install

Requires JDK 17 and Android SDK 34.

```bash
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Install the APK, open Raccoonhead once, then press **Set default** in
Settings → Raccoonhead settings (or Settings → Apps → Default apps → Home app).
Pressing Home returns to Raccoonhead.

`QUERY_ALL_PACKAGES` is requested because a launcher must enumerate installed apps.

## Notes / limitations

- Swipe-down-to-notifications uses the `expandNotificationsPanel` hidden API via
  reflection; on some Android versions/OEMs the system blocks it, in which case the
  system edge swipe still works and Raccoonhead falls back to a hint toast.
- Double-tap-to-lock needs the optional device-admin permission
  (Settings → Gestures → Enable lock permission); it only grants force-lock.
- The Weather widget has no API key: it calls Open-Meteo with your last known location
  and caches the result for 30 minutes.
- App backup is disabled on purpose: launcher widget ids are not valid after a restore
  on a different device/profile.

## Tech

Kotlin + Jetpack Compose (Material 3), single module, `AppWidgetHost` for system
widgets, `SharedPreferences` + StateFlow for all state (no database, no extra
serialization dependency). Unit tests cover fuzzy search and home-list construction:
`./gradlew :app:testDebugUnitTest`.

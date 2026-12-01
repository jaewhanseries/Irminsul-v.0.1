# Irminsul — Genshin companion

Offline-first Capacitor app with a mobile-first dashboard, Kotlin Android share receiver, and opt-in same-device Wireless ADB pairing/extraction bridge.

## Build the APK locally

Requirements: Node.js 20, Java 17, Android SDK.

```sh
npm install
npm run build
npx cap add android
python3 scripts/patch-android.py
npx cap sync android
chmod +x android/gradlew
cd android && ./gradlew assembleDebug
```

The APK is `android/app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

`.github/workflows/build-android-apk.yml` creates the Android project on each push to `main`, patches in the native Kotlin share and Wireless ADB bridges, enables CapacitorHttp, runs `assembleDebug`, and uploads an artifact named `irminsul-app-debug`. It can also be started from the Actions tab with **Run workflow**. The ADB library is retrieved from JitPack; the build runner needs Maven/JitPack access.

## Current implementation

- Compact slate-navy dashboard with a manually tracked 200-cap Original Resin counter, condensed Resin count, quick import/UID actions, SVG navigation, pity/50-50 cards, reset countdowns, active banner cards, and reset-aware daily domain rotation.
- Offline catalog generated from Genshin-DB English data pinned to commit `8e5badd60b5d894284ccc927a56c9683529d2592` (game v7.2): 126 character records, 256 weapon records, 63 artifact sets, and talent/weapon domain schedules. Source data license is included at `public/assets/data/GENSHIN-DB-LICENSE.txt`.
- Ascension material/Mora tables support planner goals; wish, build, and planner logic is separated into `modules/wishes.js`, `modules/builds.js`, `modules/planner.js`, and `modules/extractor.js` (with shared icon and schedule helpers).
- Pinned Version 7.2 Phase 2 banner schedule for Asia through December 15, 2026. It is a local snapshot, not a live feed.
- CapacitorHttp enabled for native fetch requests. The native share plugin handles `ACTION_SEND` and content-URI `ACTION_VIEW`, scans readable text for wish URLs, emits a warm-start event, and the UI auto-starts import when an authkey URL is detected.
- Opt-in native Wireless ADB bridge on Extract: TLS/SPAKE2 code pairing through libadb-android, Android RemoteInput notification reply, mDNS discovery of pairing/connect ports, a settings shortcut, manual split-screen fields, bounded logcat scanning for the latest recognized HoYoverse wish-history URL, saved-key reset, and readable trace-file fallback. The native layer accepts no arbitrary shell command from JavaScript; its only shell action is `logcat -d -t 4000`.

## Data updates

The installed APK uses only the committed catalog; it does not fetch asset packs on first launch. Maintainers can refresh the community data with `python3 scripts/update-catalog.py` (requires internet), then review the generated diff and update the pinned game-version/banner notes. `scripts/update-catalog.py` currently pins the schema's `gameVersion` and banner snapshot intentionally; update those when changing release data.

## Known limitations

- Wireless ADB pairing and logcat scanning are implemented in source but have not been validated on a physical phone or with an Android 17 build. Same-device loopback pairing, notification quick reply while the pairing dialog is open, mDNS behavior, and app-to-app log visibility depend on Android/device behavior. Android may require Nearby devices permission for mDNS; a manual port entry is available.
- Logcat scanning is best-effort: Android's Wireless ADB shell may or may not expose the relevant Genshin process log, and the wish URL may never be logged. The scanner only checks a bounded recent logcat window and does not guarantee a URL. Do not upload/share logcats or wish authkeys. The libadb-android dependency's upstream README says it has not undergone a security audit; treat pairing as a powerful local debugging trust grant and revoke Irminsul in Android Wireless debugging when no longer needed.
- Shared trace extraction scans readable text only. It does not decode compressed/protobuf binary System Trace files. The Extract-tab trace input supports text-like trace exports only.
- CapacitorHttp avoids many Android WebView CORS/User-Agent problems, but network/API availability, authkey expiry, rate limits, and server changes remain outside the app's control.
- UID scans require a public Enka showcase and a network connection. Character names/elements are matched against the bundled roster when the returned avatar ID maps cleanly.
- The bundled database includes character/weapon ascension material costs and domain schedules, but not exact character EXP, talent-level costs, or guaranteed Resin yield calculations. Planner Resin budgets are user-entered estimates.
- The banner schedule is pinned to the Asia server and may be outdated after December 15, 2026. There is no live banner feed.
- XLSX backup is not implemented; backup/restore is JSON.

Network calls are made only for user-requested wish imports or UID scans. Treat authkey URLs as secrets. Irminsul is an unofficial fan-made utility and is not affiliated with HoYoverse.

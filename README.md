# Metro Finding — Delhi Metro Travel Companion (v3.2.0)

**Developer**: Suraj (`@cyberexpert`) · **Package**: `in.cyber.metrofinding` · **Version**: `v3.2.0` (`versionCode 7`)  
Complete, offline-first Delhi Metro travel companion web app, PWA, and signed Android WebView APK.

## Project Structure

- `index.html` — Canonical self-contained offline-first application (inline CSS, JS, SVG Metro logo, and embedded metro data).
- `delhi-metro-route-finder.html` — Byte-identical compatibility copy synced from `index.html`.
- `delhi-metro.json` — Base metro dataset (including `Sikanderpur (Rapid Metro)` walking-transfer fix).
- `data/` — Canonical versioned JSON schemas (`metro-stations.json`, `metro-lines.json`, `station-gates.json`, `station-facilities.json`, `station-accessibility.json`, `station-platforms.json`, `coach-position.json`, `timetable.json`, `nearby-places.json`, `language-packs.json`, `emergency-information.json`).
- `manifest.json`, `sw.js` — Offline PWA manifest and service worker.
- `ota-manifest.json` — OTA manifest pointing to `https://guava.tail5131db.ts.net/metro/ota-manifest.json`.
- `sync_assets.ps1` — Synchronizes `index.html` → `delhi-metro-route-finder.html` and `android/app/src/main/assets/index.html` with SHA-256 verification.
- `tests/` — `data-validation.js`, `routing-tests.js`, and `e2e_test.py`.
- `reports/` — `project-comparison.md`, `data-validation.md`, `offline-validation.md`, and `test-results.md`.
- `android/` — Complete Android Studio Gradle project (`in.cyber.metrofinding`, `minSdk 24`, `targetSdk 34`, release keystore signing, adaptive + PNG mipmap icons, `MainActivity.java` native LocationManager + runtime permissions, `GeoClient.java`).
- `Metro-Finding-v3.2.0-signed.apk` — Latest signed Android release APK (v2 + v3 signature schemes).

## Highlights

- **2 Languages Only**: Pure **English** and pure **हिंदी (Hindi)** across UI controls and labels.
- **Typing & Fuzzy Search**: Inline match highlighting (`<mark>` inside `.x-suggest__title` so letters never split or disappear), keyboard-safe upward/downward auto-sizing dropdown, `adjustResize` + auto-hide bottom nav bar while typing, Origin → Destination auto-advance, and phonetic + Levenshtein + alias spelling tolerance (`"kajuri"`, `"rajiv chawk"`, `"cp"`, `"ndls"`).
- **Top-3 Closest Metro Stations & Hybrid GPS**: Combines Android `LocationManager` + WebView Geolocation + runtime location permissions to display the 3 closest Metro stations with distance and walking/e-rickshaw estimate.
- **Full Expanded Route Timeline, Fare & Platform Guide**: Always shows every station numbered (`#1`..`#N`), DMRC distance-based **Token / QR, Smart Card (10%/20% off-peak), and Sunday/Holiday Fares** (including Airport Express), prominent **Towards `<Terminal>`** callout, and verified **Platform numbers** (`data/station-platforms.json`) for 20 major Delhi Metro hubs.
- **Map Modes (`Transit`, `Satellite`, `Live`)**: Built-in offline Yamuna River + green belt terrain SVG **Satellite** view (100% offline), collision-free station labels, white-cased routes, double-tap zoom, plus optional online Satellite imagery toggle when connected.
- **Live Navigation**: Fixed speed calculation, transient GPS retry + instant `Time-mode (Est.)` toggle, current line & interchange countdown bar, Journey Resume checkpoint, and missed-station detection.

## Verification

```powershell
node tests/data-validation.js
node tests/routing-tests.js
python tests/e2e_test.py
```

## Android Release Build

```powershell
powershell -ExecutionPolicy Bypass -File .\sync_assets.ps1
cd android
gradle assembleRelease --no-daemon
apksigner verify --verbose app\build\outputs\apk\release\app-release.apk
```

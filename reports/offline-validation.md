# Offline-First & Online-Optional Validation Report

## Browser Strict-Offline Verification (Playwright + Headless Microsoft Edge)

- **Network Interception**: Unmocked `http://` and `https://` requests aborted via Playwright `page.route("**/*", ...)` on `file:///.../index.html`.
- **Console & Page Errors**: 0 `pageerror` and 0 `console.error` across startup, routing, multi-stop planning, autocomplete (English & Hindi), recent searches, favorites, Hub tools, map search/filters, Live navigation, Journey Resume after page reload, and Settings (Language, Theme, Battery Saver).
- **Zero External Assets**: `tests/data-validation.js` verified zero Google Fonts or CDN references in `index.html`.

## Online Failure, OTA, Validation & Rollback Tests

- Insecure `http://` update URLs rejected by `connectivity.checkUrl`.
- Unreachable `https://` OTA / dataset endpoints handled cleanly via bounded timeout/rejection without crashing or overwriting local data.
- Invalid dataset update (`{ stations: [], lines: [] }`) rejected by `applyDatasetUpdate`; 275 stations remained active.
- Valid modified dataset update (`version: "2027-01-01-test"`) applied atomically and cleanly reverted via `rollbackDataset()` to `"2026-12-24"`.
- OTA manifest (`ota-manifest.json`) verified for app & dataset upgrade checks plus 6-hour background throttle.

## Android Signed Release APK & Device Scope

- **Signed APK Built & Installed**: Built `Metro-Finding-v3.1.1-signed.apk` (`in.cyber.metrofinding`, Gradle 8.9 + JDK 17 + Android SDK build-tools 34.0.0) and installed/cold-launched on physical device `RMX3951` (Android 16) via wireless ADB.
- **Not Executed Live on Physical Device**: Airplane-mode cold launch (`Tests A/N`), real-world GPS tunnel loss (`90 s` `(andaza)` transition while riding metro), and live hosted OTA download from `https://guava.tail5131db.ts.net/metro/ota-manifest.json` (which currently returns HTTP 404 until uploaded by the site owner).
- **PWA Service Worker Install**: `file://` protocol intentionally skips Service Worker registration; HTTPS localhost/hosting install test requires serving over HTTP(S).

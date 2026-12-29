# Verification & Test Results (v3.2.0)

Updated after final `Metro Finding v3.2.0` (`in.cyber.metrofinding` · Developer: `Suraj (@cyberexpert)`) edits and signed APK rebuild on `2026-12-27`:

| Suite | Command | Result | Evidence |
|---|---|---|---|
| Asset Sync | `powershell -ExecutionPolicy Bypass -File sync_assets.ps1` | **PASS** | `index.html`, `delhi-metro-route-finder.html`, and `android/app/src/main/assets/index.html` synced byte-identically |
| Data & 11 Schema Validation | `node tests/data-validation.js` | **PASS** | All 11 `data/*.json` schemas valid, 275 stations, 14 lines, 3 walking transfers, 0 external CDNs/fonts |
| Independent Node Routing | `node tests/routing-tests.js` | **PASS** | 7/7 suites passed (Pink 9 stops, Azadpur Yellow Line path, Kashmere Gate–Hauz Khas, Sikanderpur 3-min walk, Noida 5-min walk + reverse, Dhaula Kuan 8-min walk, edge cases) |
| V3 Strict-Offline + V3.2 UI/UX E2E | `python tests/e2e_test.py` | **PASS** | Unmocked `http://`/`https://` aborted; verified routing, Multi-Stop, `.x-recent` fix, fuzzy search (`kajuri`, `rajiv chawk`, `cp`), auto-focus advance `#from`→`#to`, zero-jump auto-route + `#go` View summary button, DMRC distance/Smart Card/Sunday/Airport Express Fare calculation, verified Platform 1..6 numbers at 20 major hubs, always-expanded station list, strictly 2 languages (`en`/`hi`), Top-3 nearest stations, offline `Satellite` map mode, Live `Time-mode (Est.)` & resume, OTA manifest & rollback |
| Mobile Visual Viewport Audit | Playwright (`360x800`) | **PASS** | Visually verified `[hidden]` rules, unclipped topbar, inline `<mark>` suggestions, expanded timeline, Satellite map pin padding, and clean Live screen |
| Signed Release APK Build | `gradle assembleRelease` + `apksigner.bat verify --verbose` | **PASS** | `Metro-Finding-v3.2.0-signed.apk` (`in.cyber.metrofinding`, `versionCode 7`, `versionName 3.2.0`) verified with APK Signature Scheme v2 (`true`) and v3 (`true`) |

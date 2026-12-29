# Project Comparison & Consolidation Decisions (V1 Baseline → V2 → V3)

| Area | Original Baseline (ZIP) | V2 Consolidation | V3 Travel Companion |
|---|---|---|---|
| Core Graph & Data | 275 stations, 14 lines, broken Sikanderpur walk | Sikanderpur mapped to `Sikanderpur (Rapid Metro)` (3-min walk), `validateMetroData()` | Added 11 versioned schemas under `data/` with stable `DM-001`..`DM-275` station IDs |
| Routing & Alternatives | Single Dijkstra with hardcoded `PREFER_WITHIN = 4` & `WALK_EXTRA = 2` | Explicit `Fastest`, `Min Changes`, `Min Walking`; exact walking duration | Added **Multi-Stop Planner**, **Accessible** preference, and verified accessibility status checks |
| Companion Intelligence | None | Map search + line filters | Added **Station Explorer**, **Gate Finder**, **First/Last Train Timetable**, **Coach Position**, **Smart Interchange**, **Nearby POIs**, **QR Scanner** |
| Live Assistance | Basic GPS snap, 80 km/h gauge | Accuracy filter, 2-fix hysteresis, Pause/Resume/Confirm-End, Wake Lock | Added **Journey Resume** checkpoint, **Missed Station Detection**, **Custom Alert Thresholds (1/2/3)**, **Offline VoiceEngine**, **Journey Statistics** |
| Personal & Offline Ops | Recent 5 (`.x-example` bug), dark mode | Fixed `.x-recent`, favorites, Share, Hinglish/Hindi/English | Added **Daily Commute**, **Monthly Expense Tracker**, **Emergency Assistance**, **Connectivity Manager**, **Atomic Dataset Update & Rollback**, **Backup/Restore**, **Battery Saver** |
| Android Wrapper | Incomplete flat `src/` | Complete `android/app/src/main/...` Gradle project | Added `CAMERA` permission + `GeoClient.onPermissionRequest` for QR scanner, optional `INTERNET` for optional updates |

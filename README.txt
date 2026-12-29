Delhi Metro Route Finder - source code
- delhi-metro-route-finder.html : single self-contained offline file (CSS, JS, station data inline). Open in Chrome/Edge on phone/PC; works offline. For GPS & PWA install, host on HTTPS or localhost.
- index.html + manifest.json + sw.js : synced PWA-ready web entrypoints.
- delhi-metro.json : raw station/line/walking-transfer JSON dataset.
- sync_assets.ps1 : copies delhi-metro-route-finder.html to index.html and android/assets/index.html.
Data: MyMetro.in, (c) OpenStreetMap contributors (ODbL), checked 24 Dec 2026. Timings & fares approximate.

android/ : Gradle-ready Android WebView wrapper (package in.surajmodi.metro, minSdk 24, targetSdk 34).
- Loads assets/index.html on https://appassets.androidplatform.net/ so GPS works.
- Handles tab-aware Back navigation and MetroNative bridge (Notification + TextToSpeech + Vibration alerts).

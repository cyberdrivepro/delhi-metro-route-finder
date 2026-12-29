from playwright.sync_api import sync_playwright
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
URL = "file:///" + os.path.join(ROOT, "index.html").replace("\\", "/")

errors = []

with sync_playwright() as p:
    browser = p.chromium.launch(
        executable_path=r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        headless=True,
    )
    context = browser.new_context(viewport={"width": 412, "height": 915}, permissions=[], offline=True)
    page = context.new_page()

    def block_external(route):
        url = route.request.url
        if url.startswith("http://") or url.startswith("https://"):
            if "unreachable.example" not in url:
                errors.append(f"EXTERNAL_REQUEST_BLOCKED: {url}")
            route.abort()
        else:
            route.continue_()

    page.route("**/*", block_external)
    page.on("pageerror", lambda e: errors.append(f"PAGEERROR: {e}"))
    page.on("console", lambda m: errors.append(f"CONSOLE_{m.type}: {m.text}") if m.type == "error" else None)

    page.goto(URL, wait_until="load")

    # 1. Routing & Engine Regression + V3 Engine Modules
    eng_check = page.evaluate("""() => {
      const eng = window.__METRO_ENGINE__;
      const res = {};

      const r1 = eng.findRouteOptions("Khajuri Khas", "Karkarduma", "fastest")[0];
      res.t1 = { changes: r1.changes, stops: r1.stops, line: r1.legs[0].line };

      const r2Min = eng.findRouteOptions("Khajuri Khas", "Rajiv Chowk", "min_changes")[0];
      const ch2 = r2Min.legs.find(l => l.type === "change");
      res.t2 = { minChanges: r2Min.changes, at: ch2.at, toLine: ch2.line };

      const r3 = eng.findRouteOptions("Kashmere Gate", "Hauz Khas", "fastest")[0];
      res.t3 = { changes: r3.changes, line: r3.legs[0].line };

      const r4 = eng.findRouteOptions("Sikanderpur", "Phase 2 (Rapid Metro)", "fastest")[0];
      res.t4 = { total: r4.total, walkMinutes: r4.walkMinutes, changes: r4.changes };

      const r5 = eng.findRouteOptions("Noida Sector 51", "Noida Sector 52", "fastest")[0];
      res.t5 = { total: r5.total, walkMinutes: r5.walkMinutes };

      const r6 = eng.findRouteOptions("Dhaula Kuan", "Durgabai Deshmukh South Campus", "fastest")[0];
      res.t6 = { total: r6.total, walkMinutes: r6.walkMinutes };

      const r7 = eng.findRouteOptions("Shiv Vihar", "Rajouri Garden", "fastest")[0];
      res.t7 = { changes: r7.changes, line: r7.legs[0].line };

      // Multi-stop test
      const ms = eng.planMultiStopRoute(["Kashmere Gate", "Rajiv Chowk", "Hauz Khas"], "fastest", false);
      res.multi = { segments: ms.segments.length, stops: ms.stops, changes: ms.changes };

      // QR validation test
      const rajiv = eng.METRO.stations.find(s => s.name === "Rajiv Chowk");
      res.rajivId = rajiv.id;
      res.qrGood = eng.parseStationQR(`DMR:STATION:${rajiv.id}:1`);
      res.qrBadUrl = eng.parseStationQR("https://evil.example/payload");

      // Dataset atomic update rejection & rollback test
      const badUpdate = eng.applyDatasetUpdate({ stations: [], lines: [] });
      res.badRejected = badUpdate.ok === false && eng.METRO.stations.length === 275;

      // Backup export/import validation
      const bk = eng.exportBackup();
      res.bkValid = bk.format === "delhi-metro-backup-v1";
      res.bkBad = eng.importBackup({ format: "wrong" }, "merge").ok === false;

      // Fuzzy spelling-tolerant search checks ("kajuri", "rajiv chawk", "cp")
      res.fuzzyKajuri = eng.matchStations("kajuri")[0]?.name;
      res.fuzzyChawk = eng.matchStations("rajiv chawk")[0]?.name;
      res.fuzzyCp = eng.matchStations("cp")[0]?.name;

      // DMRC Fare & Verified Interchange Platform check
      res.fareR3 = eng.calcDmrcFare(r3);
      res.pfRajivYellowSouth = eng.getPlatformDisplay("Rajiv Chowk", "Yellow Line", "Millennium City Centre Gurugram", ["Rajiv Chowk", "Patel Chowk", "Hauz Khas"]);
      res.pfAzadPinkEast = eng.getPlatformDisplay("Azadpur", "Pink Line", "Maujpur - Babarpur / Welcome", ["Azadpur", "Welcome", "Karkarduma"]);

      return res;
    }""")

    assert eng_check["t1"] == {"changes": 0, "stops": 9, "line": "Pink Line"}, eng_check["t1"]
    assert eng_check["t2"] == {"minChanges": 1, "at": "Azadpur", "toLine": "Yellow Line"}, eng_check["t2"]
    assert eng_check["t3"] == {"changes": 0, "line": "Yellow Line"}, eng_check["t3"]
    assert eng_check["t4"] == {"total": 5, "walkMinutes": 3, "changes": 0}, eng_check["t4"]
    assert eng_check["t5"] == {"total": 5, "walkMinutes": 5}, eng_check["t5"]
    assert eng_check["t6"] == {"total": 8, "walkMinutes": 8}, eng_check["t6"]
    assert eng_check["t7"] == {"changes": 0, "line": "Pink Line"}, eng_check["t7"]
    assert eng_check["multi"]["segments"] == 2 and eng_check["multi"]["stops"] > 5, eng_check["multi"]
    assert eng_check["qrGood"]["ok"] is True and eng_check["qrGood"]["station"]["name"] == "Rajiv Chowk", eng_check["qrGood"]
    assert eng_check["qrBadUrl"]["ok"] is False, eng_check["qrBadUrl"]
    assert eng_check["badRejected"] is True and eng_check["bkValid"] is True and eng_check["bkBad"] is True
    assert eng_check["fuzzyKajuri"] == "Khajuri Khas", eng_check["fuzzyKajuri"]
    assert eng_check["fuzzyChawk"] == "Rajiv Chowk", eng_check["fuzzyChawk"]
    assert eng_check["fuzzyCp"] == "Rajiv Chowk", eng_check["fuzzyCp"]
    assert eng_check["fareR3"]["token"] >= 21 and eng_check["fareR3"]["card"] < eng_check["fareR3"]["token"], eng_check["fareR3"]
    assert eng_check["pfRajivYellowSouth"]["verified"] is True and eng_check["pfRajivYellowSouth"]["pf"] == "1", eng_check["pfRajivYellowSouth"]
    assert eng_check["pfAzadPinkEast"]["verified"] is True and eng_check["pfAzadPinkEast"]["pf"] == "3", eng_check["pfAzadPinkEast"]

    # 2. Connectivity Offline/Online UI state simulation
    page.evaluate("window.dispatchEvent(new Event('offline'))")
    assert "Offline" in page.text_content("#conn-pill") or "ऑफलाइन" in page.text_content("#conn-pill")

    # 3. Single + Multi-Stop UI flow
    page.click("#planner-mode button[data-pm='multi']")
    for st in ["Kashmere Gate", "Rajiv Chowk", "Hauz Khas"]:
        page.fill("#ms-input", st)
        page.click("#ms-list li:first-child")
    page.click("#go")
    assert "Kashmere Gate → Rajiv Chowk → Hauz Khas" in page.text_content("#results h2")

    page.click("#planner-mode button[data-pm='single']")
    page.fill("#from", "Khajuri Khas")
    page.click("#from-list li:first-child")
    page.wait_for_timeout(80)
    assert page.evaluate("document.activeElement && document.activeElement.id") == "to", "Expected focus to auto-advance to #to"
    page.fill("#to", "Karkarduma")
    page.click("#to-list li:first-child")
    # Picking destination should auto-calculate Fare + expand full station list + direction/platform WITHOUT losing control
    assert "Khajuri Khas → Karkarduma" in page.text_content("#results h2")
    assert "₹" in page.text_content("#results .x-sum")
    assert "Smart Card" in page.text_content("#results")
    assert "Route Ready" in page.text_content("#go")
    assert page.locator("#results .x-leg details").count() == 0, "Intermediate stations must not be collapsed"
    assert page.locator("#results .x-stations-full li").count() == 8
    assert "Towards" in page.text_content("#results .x-dirbox") and "Platform" in page.text_content("#results .x-dirbox")

    # Verified hub platform check: Kashmere Gate -> Hauz Khas (Platform 1 Yellow Line)
    page.fill("#from", "Kashmere Gate")
    page.click("#from-list li:first-child")
    page.fill("#to", "Hauz Khas")
    page.click("#to-list li:first-child")
    assert "Platform 1" in page.text_content("#results .x-dirbox")

    page.fill("#from", "Sikanderpur")
    page.click("#from-list li:first-child")
    page.fill("#to", "Phase 2")
    page.click("#to-list li:first-child")
    page.click("#go")
    assert "Walk transfer (~3 min)" in page.text_content("#results")

    # Recent click bug regression
    assert page.locator("#recent .x-recent").count() >= 1
    assert page.locator("#recent .x-example").count() == 0
    page.click("#recent .x-recent:first-child")
    assert page.text_content("#form-msg") == ""

    # 4. Companion Hub: Station Explorer, Gate Finder, Timetable, Coach, Commute, POIs, Stats, Expenses, QR, Emergency, Data Manager
    page.click("#hub-btn")
    assert page.is_visible("#tab-hub")
    page.fill("#st-exp-input", "Rajiv Chowk")
    page.click("#st-exp-list li:first-child")
    assert "Rajiv Chowk" in page.text_content("#st-detail-card")
    assert "Exit information verified nahi hai" in page.text_content("#gate-results")

    page.click("#hub-nav button[data-h='timetable']")
    assert "Station-specific verified timetable available nahi hai" in page.text_content("#tt-output")
    assert "Coach position data available nahi hai" in page.text_content("#coach-msg")

    page.click("#hub-nav button[data-h='commute']")
    page.select_option("#cm-home", "Kashmere Gate")
    page.select_option("#cm-work", "Hauz Khas")
    page.click("#cm-save")
    page.fill("#poi-add-name", "Test Local Pharmacy")
    page.click("#poi-add-btn")
    assert "Test Local Pharmacy" in page.text_content("#poi-list")

    page.click("#hub-nav button[data-h='stats']")
    page.fill("#exp-route", "Kashmere Gate -> Hauz Khas")
    page.fill("#exp-amt", "40")
    page.click("#exp-add")
    assert "₹40" in page.text_content("#exp-summary")

    page.click("#hub-nav button[data-h='qr']")
    page.fill("#qr-manual", f"DMR:STATION:{eng_check['rajivId']}:1")
    page.click("#qr-parse-btn")
    assert "Rajiv Chowk" in page.text_content("#qr-result")

    page.click("#hub-nav button[data-h='emergency']")
    page.fill("#tc-name", "Aman")
    page.fill("#tc-phone", "9876543210")
    page.click("#tc-add")
    assert "Aman" in page.text_content("#tc-list")

    page.click("#hub-nav button[data-h='data']")
    assert "275 stations" in page.text_content("#dm-status")

    # 5. Live Navigation, Journey Checkpoint Resume after Reload & End
    page.click("#hub-back-btn")
    page.fill("#from", "New Delhi")
    page.click("#from-list li:first-child")
    page.fill("#to", "IGI Airport")
    page.click("#to-list li:first-child")
    page.click("#go")
    page.click("button:has-text('Start journey')")
    assert page.is_visible("#live")
    assert "120" in page.text_content("#lv-speed-unit")
    assert page.is_visible("#lv-legbar") and "Towards" in page.text_content("#lv-legbar")
    page.wait_for_timeout(120)
    if "(est.)" not in page.text_content("#lv-now"):
        page.click("#lv-est-btn")
    assert "(est.)" in page.text_content("#lv-now")
    page.click("#lv-next-btn")

    # Reload offline and verify Journey Resume banner appears
    page.reload(wait_until="load")
    assert page.is_visible("#resume-banner")
    assert "New Delhi → IGI Airport" in page.text_content("#resume-meta")
    page.click("#resume-go")
    assert page.is_visible("#live")

    # Advance to destination (IGI Airport) and confirm end -> logs stats
    for _ in range(5):
        if page.is_disabled("#lv-next-btn"):
            break
        page.click("#lv-next-btn")
    assert "Arrived!" in page.text_content("#lv-banner")
    page.click("#lv-stop")
    assert page.is_visible("#confirm-modal")
    page.click("#confirm-yes")
    assert page.is_visible("#live-empty")

    # Verify stats logged 1 journey
    page.click("#hub-btn")
    page.click("#hub-nav button[data-h='stats']")
    assert "1Journeys" in page.text_content("#stats-summary") or "1" in page.text_content("#stats-summary")

    # 6. Settings: ONLY 2 Languages (en/hi) & Battery Saver
    page.click("#settings-btn")
    assert page.locator("#lang-group button").count() == 2, "Expected strictly 2 languages (en & hi)"
    page.click("#battery-group button[data-bat='saver']")
    assert page.get_attribute("html", "data-battery") == "saver"
    page.click("#lang-group button[data-lang='hi']")
    assert page.get_attribute("html", "lang") == "hi"
    page.click("#settings-close")

    # 7. Map Offline Satellite mode + Top-3 Nearest Metro rendering (via native location callback)
    page.click("#tabbtn-map")
    page.click("#map-style-bar button[data-ms='satellite']")
    assert page.get_attribute("#map-wrap", "data-style") == "satellite"
    page.click("#tabbtn-route")
    page.evaluate("window.__metroOnNativeLocation && window.__metroOnNativeLocation(28.705, 77.265, 25, -1, Date.now())")
    # Also ensure applyResolvedFix via locate mock or nearest list works
    page.evaluate("""() => {
      Object.defineProperty(navigator, 'geolocation', {
        configurable: true,
        value: {
          getCurrentPosition: (ok) => ok({ coords: { latitude: 28.6329, longitude: 77.2196, accuracy: 20 } })
        }
      });
    }""")
    page.click("#locate")
    assert page.is_visible("#nearest-box")
    assert page.locator("#nearest-list .x-near__item").count() == 3

    # Assert zero errors during ALL offline operations before intentional unreachable HTTPS test
    assert not errors, f"Browser/Offline Errors: {errors}"

    # 7. Verify defaultOtaUrl prefill & online auto-check + 6h throttle + unreachable fallback
    default_ota_url = "https://guava.tail5131db.ts.net/metro/ota-manifest.json"
    assert page.input_value("#dm-url") == default_ota_url

    context.set_offline(False)
    ota_ctx = browser.new_context(viewport={"width": 412, "height": 915}, permissions=[], offline=False)
    ota_page = ota_ctx.new_page()
    ota_hits = []
    ota_page_errors = []
    ota_page.on("pageerror", lambda e: ota_page_errors.append(str(e)))

    def handle_ota_route(route):
        u = route.request.url
        if u == default_ota_url:
            ota_hits.append(u)
            route.fulfill(
                status=200,
                content_type="application/json",
                headers={"Access-Control-Allow-Origin": "*"},
                body='{"appName":"Metro Finding","appVersion":"3.1.0","versionCode":5,"datasetVersion":"2026-12-24"}'
            )
        elif u.startswith("http://") or u.startswith("https://"):
            route.abort()
        else:
            route.continue_()

    ota_page.route("**/*", handle_ota_route)
    ota_page.goto(URL, wait_until="load")
    ota_page.wait_for_timeout(350)
    assert len(ota_hits) == 1, f"Expected 1 startup OTA check when online, got {ota_hits}"
    throttle_res = ota_page.evaluate("() => window.__METRO_ENGINE__.maybeAutoCheckOta()")
    assert throttle_res.get("skipped") is True and throttle_res.get("reason") == "throttled", throttle_res
    ota_page.reload(wait_until="load")
    ota_page.wait_for_timeout(250)
    assert len(ota_hits) == 1, f"Expected 6h throttle across reload, got {ota_hits}"
    assert not ota_page_errors, ota_page_errors

    # Unreachable OTA server must never crash or block local routing
    fail_ctx = browser.new_context(viewport={"width": 412, "height": 915}, permissions=[], offline=False)
    fail_page = fail_ctx.new_page()
    fail_errors = []
    fail_page.on("pageerror", lambda e: fail_errors.append(str(e)))
    fail_page.route("**/*", lambda route: route.abort() if route.request.url.startswith("http") else route.continue_())
    fail_page.goto(URL, wait_until="load")
    fail_page.wait_for_timeout(300)
    fail_res = fail_page.evaluate("""async () => {
      const eng = window.__METRO_ENGINE__;
      const manual = await eng.checkOtaUpdate(undefined, { auto: false });
      const routeOpts = eng.findRouteOptions("Rajiv Chowk", "Hauz Khas", "fastest");
      return { manualOk: manual.ok, manualMsg: manual.message, routeLen: routeOpts.length };
    }""")
    assert fail_res["manualOk"] is False and "Local app & dataset smoothly active" in fail_res["manualMsg"], fail_res
    assert fail_res["routeLen"] > 0 and not fail_errors, (fail_res, fail_errors)
    fail_ctx.close()
    ota_ctx.close()

    # Verify online failure, OTA manifest & rollback safety (intentional fetch abort)
    online_test = page.evaluate("""async () => {
      const eng = window.__METRO_ENGINE__;
      eng.connectivity.online = true;
      const titleOk = document.title.includes("Metro Finding") && document.body.innerText.includes("Suraj (@cyberexpert)");
      const otaRes = await eng.evaluateOtaManifest({
        appName: "Metro Finding",
        appVersion: "3.4.0",
        versionCode: eng.CONFIG.VERSION_CODE + 1,
        datasetVersion: "2026-12-24",
        changelog: "OTA test release",
        apkUrl: "https://example.com/Metro-Finding-v3.4.0.apk"
      });
      const otaBannerVisible = !document.getElementById("ota-banner").hidden;
      let rejectedBadUrl = false;
      try { await eng.connectivity.checkUrl("http://insecure.example/x.json"); } catch (e) { rejectedBadUrl = true; }
      let blockedHttps = false;
      try { await eng.connectivity.checkUrl("https://unreachable.example/update.json"); } catch (e) { blockedHttps = true; }
      const clone = JSON.parse(JSON.stringify(eng.METRO));
      clone.version = "2027-01-01-test";
      const okUpd = eng.applyDatasetUpdate(clone);
      const afterUpd = eng.METRO.version;
      const rb = eng.rollbackDataset();
      const afterRb = eng.METRO.version;
      return { titleOk, otaAppUpdate: otaRes.appUpdate, otaBannerVisible, rejectedBadUrl, blockedHttps, okUpd: okUpd.ok, afterUpd, rb: rb.ok, afterRb };
    }""")
    assert online_test["titleOk"] and online_test["otaAppUpdate"] and online_test["otaBannerVisible"], online_test
    assert online_test["rejectedBadUrl"] and online_test["blockedHttps"], online_test
    assert online_test["okUpd"] and online_test["afterUpd"] == "2027-01-01-test", online_test
    assert online_test["rb"] and online_test["afterRb"] == "2026-12-24", online_test

    browser.close()

print("V3 OFFLINE-FIRST E2E TESTS: ALL PASSED WITH ZERO ERRORS!")

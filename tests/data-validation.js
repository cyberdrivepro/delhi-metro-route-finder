"use strict";
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const assert = require("assert");

const ROOT = path.resolve(__dirname, "..");
const dataDir = path.join(ROOT, "data");
const indexPath = path.join(ROOT, "index.html");
const compatPath = path.join(ROOT, "delhi-metro-route-finder.html");
const androidIndexPath = path.join(ROOT, "android", "app", "src", "main", "assets", "index.html");

function sha256(file) {
  return crypto.createHash("sha256").update(fs.readFileSync(file)).digest("hex");
}

const hIndex = sha256(indexPath);
assert.strictEqual(sha256(compatPath), hIndex, "delhi-metro-route-finder.html must match index.html");
assert.strictEqual(sha256(androidIndexPath), hIndex, "android/app/src/main/assets/index.html must match index.html");

const requiredSchemas = [
  "metro-stations.json", "metro-lines.json", "station-gates.json", "station-facilities.json",
  "station-accessibility.json", "station-platforms.json", "coach-position.json", "timetable.json",
  "nearby-places.json", "language-packs.json", "emergency-information.json"
];
for (const f of requiredSchemas) {
  const full = path.join(dataDir, f);
  assert.ok(fs.existsSync(full), `Missing schema file: ${f}`);
  JSON.parse(fs.readFileSync(full, "utf8"));
}

const stSchema = JSON.parse(fs.readFileSync(path.join(dataDir, "metro-stations.json"), "utf8"));
const lnSchema = JSON.parse(fs.readFileSync(path.join(dataDir, "metro-lines.json"), "utf8"));
const html = fs.readFileSync(indexPath, "utf8");
const m = html.match(/<script type="application\/json" id="metro-data">([\s\S]*?)<\/script>/);
assert.ok(m, "Embedded #metro-data script missing in index.html");
const embedded = JSON.parse(m[1]);

assert.deepStrictEqual(embedded.stations, stSchema.stations, "Embedded stations must match data/metro-stations.json");
assert.deepStrictEqual(embedded.lines, lnSchema.lines, "Embedded lines must match data/metro-lines.json");
assert.deepStrictEqual(embedded.walking_transfers, lnSchema.walking_transfers, "Embedded walking_transfers must match data/metro-lines.json");

assert.strictEqual(embedded.stations.length, 275, "Expected 275 stations");
assert.strictEqual(embedded.lines.length, 14, "Expected 14 line entries");

const stMap = new Map();
const idSet = new Set();
for (const s of embedded.stations) {
  assert.ok(s.id && !idSet.has(s.id), `Missing or duplicate station id: ${s.id}`);
  idSet.add(s.id);
  assert.ok(!stMap.has(s.name), `Duplicate station name: ${s.name}`);
  assert.ok(typeof s.lat === "number" && s.lat >= 27.5 && s.lat <= 29.5, `Invalid lat for ${s.name}`);
  assert.ok(typeof s.lng === "number" && s.lng >= 76.0 && s.lng <= 78.5, `Invalid lng for ${s.name}`);
  stMap.set(s.name, s);
}

const lineMembership = new Map();
for (const l of embedded.lines) {
  for (const stName of l.stations) {
    assert.ok(stMap.has(stName), `Line ${l.name} references unknown station: ${stName}`);
    if (!lineMembership.has(stName)) lineMembership.set(stName, new Set());
    lineMembership.get(stName).add(l.name);
  }
}
for (const s of embedded.stations) {
  assert.ok(lineMembership.has(s.name), `Orphan station not in any line list: ${s.name}`);
}

assert.strictEqual(embedded.walking_transfers.length, 3);
for (const [a, b, mins] of embedded.walking_transfers) {
  assert.ok(stMap.has(a) && lineMembership.has(a), `Invalid walk start: ${a}`);
  assert.ok(stMap.has(b) && lineMembership.has(b), `Invalid walk end: ${b}`);
  assert.ok(typeof mins === "number" && mins > 0);
}

assert.ok(!/fonts\.googleapis\.com|fonts\.gstatic\.com|cdn\.|unpkg\.com/i.test(html), "index.html must have zero external CDN dependencies");

console.log("V3 DATA & SCHEMA VALIDATION PASSED:", {
  schemaFiles: requiredSchemas.length,
  stations: embedded.stations.length,
  lines: embedded.lines.length,
  sha256: hIndex
});

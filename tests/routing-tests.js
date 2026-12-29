"use strict";
const fs = require("fs");
const path = require("path");
const assert = require("assert");

const ROOT = path.resolve(__dirname, "..");
const data = JSON.parse(fs.readFileSync(path.join(ROOT, "delhi-metro.json"), "utf8"));

const PHYS = {
  "Pink Line (Majlis Park - Maujpur)": "Pink Line",
  "Magenta Line (Majlis Park - Deepali Chowk)": "Magenta Line"
};
const phys = (l) => PHYS[l] || l;
const HOP_MIN = { "Airport Express": 4, "Rapid Metro": 2, "Aqua Line": 2 };
const hopTime = (l) => (HOP_MIN[l] != null ? HOP_MIN[l] : 2.2);

const linesAt = new Map();
for (const l of data.lines) {
  for (const s of l.stations) {
    if (!linesAt.has(s)) linesAt.set(s, []);
    linesAt.get(s).push(l.name);
  }
}

const nodes = [];
const adj = [];
const nodeId = new Map();
function getNode(st, ln) {
  const k = st + "|" + ln;
  if (!nodeId.has(k)) { nodeId.set(k, nodes.length); nodes.push({ station: st, line: ln }); adj.push([]); }
  return nodeId.get(k);
}
function link(a, b, cost, type) { adj[a].push({ to: b, cost, type }); }

for (const l of data.lines) {
  for (let i = 1; i < l.stations.length; i++) {
    const a = getNode(l.stations[i - 1], l.name), b = getNode(l.stations[i], l.name);
    link(a, b, hopTime(l.name), "ride");
    link(b, a, hopTime(l.name), "ride");
  }
}
for (const [st, lines] of linesAt.entries()) {
  for (const la of lines) {
    for (const lb of lines) {
      if (la === lb) continue;
      if (phys(la) === phys(lb)) link(getNode(st, la), getNode(st, lb), 0, "same");
      else link(getNode(st, la), getNode(st, lb), 6, "change");
    }
  }
}
for (const [a, b, mins] of data.walking_transfers) {
  for (const la of linesAt.get(a) || []) {
    for (const lb of linesAt.get(b) || []) {
      link(getNode(a, la), getNode(b, lb), mins, "walk");
      link(getNode(b, lb), getNode(a, la), mins, "walk");
    }
  }
}

function shortest(from, to) {
  if (!linesAt.has(from) || !linesAt.has(to) || from === to) return null;
  const dist = new Float64Array(nodes.length).fill(Infinity);
  const prev = new Int32Array(nodes.length).fill(-1);
  const how = new Array(nodes.length);
  const pq = [];
  for (const l of linesAt.get(from)) {
    const s = getNode(from, l);
    dist[s] = 0; pq.push([0, s]);
  }
  while (pq.length) {
    pq.sort((x, y) => x[0] - y[0]);
    const [d, u] = pq.shift();
    if (d > dist[u]) continue;
    if (nodes[u].station === to) {
      const pathNodes = [];
      for (let cur = u; cur !== -1; cur = prev[cur]) {
        pathNodes.unshift({ station: nodes[cur].station, line: nodes[cur].line, how: how[cur] });
      }
      return { time: d, path: pathNodes };
    }
    for (const e of adj[u]) {
      const nd = d + e.cost;
      if (nd < dist[e.to] - 1e-9) {
        dist[e.to] = nd; prev[e.to] = u; how[e.to] = e.type;
        pq.push([nd, e.to]);
      }
    }
  }
  return null;
}

// 1. Khajuri Khas -> Karkarduma: 0 interchanges, 9 stops, Pink Line
const r1 = shortest("Khajuri Khas", "Karkarduma");
assert.ok(r1, "Route 1 must exist");
assert.strictEqual(r1.path.filter((p) => p.how === "change").length, 0);
assert.strictEqual(r1.path.filter((p) => p.how === "ride").length, 9);
assert.ok(r1.path.every((p) => phys(p.line) === "Pink Line"));

// 2. Khajuri Khas -> Rajiv Chowk: fastest (2 changes via Welcome/Kashmere Gate) vs min-changes (1 change at Azadpur)
const r2 = shortest("Khajuri Khas", "Rajiv Chowk");
assert.ok(r2, "Route 2 fastest must exist");
assert.ok(r2.time < 40, "Fastest route via Welcome/Kashmere Gate should be under 40 min");
// Verify 1-change path via Azadpur onto Yellow Line also exists
const pinkToAzadpur = shortest("Khajuri Khas", "Azadpur");
const azadpurToRajiv = shortest("Azadpur", "Rajiv Chowk");
assert.ok(pinkToAzadpur && azadpurToRajiv);
assert.strictEqual(pinkToAzadpur.path.filter((p) => p.how === "change").length, 0);
assert.strictEqual(azadpurToRajiv.path.filter((p) => p.how === "change").length, 0);

// 3. Kashmere Gate -> Hauz Khas: Direct Yellow Line
const r3 = shortest("Kashmere Gate", "Hauz Khas");
assert.ok(r3, "Route 3 must exist");
assert.strictEqual(r3.path.filter((p) => p.how === "change").length, 0);
assert.ok(r3.path.every((p) => p.line === "Yellow Line"));

// 4. Sikanderpur -> Phase 2 (Rapid Metro): exact 3-min walking transfer, 0 metro interchanges
const r4 = shortest("Sikanderpur", "Phase 2 (Rapid Metro)");
assert.ok(r4, "Route 4 must exist");
assert.strictEqual(r4.path.filter((p) => p.how === "walk").length, 1);
assert.strictEqual(r4.path.filter((p) => p.how === "change").length, 0);
assert.strictEqual(Math.round(r4.time), 5); // 3 min walk + 2 min Rapid Metro hop

// 5. Noida Sector 51 -> Noida Sector 52: 5-min walking transfer + reverse
const r5 = shortest("Noida Sector 51", "Noida Sector 52");
assert.ok(r5 && r5.path.some((p) => p.how === "walk") && Math.round(r5.time) === 5);
const r5rev = shortest("Noida Sector 52", "Noida Sector 51");
assert.ok(r5rev && Math.round(r5rev.time) === 5);

// 6. Dhaula Kuan -> Durgabai Deshmukh South Campus: 8-min walking transfer
const r6 = shortest("Dhaula Kuan", "Durgabai Deshmukh South Campus");
assert.ok(r6 && r6.path.some((p) => p.how === "walk") && Math.round(r6.time) === 8);

// 7. Unknown / same station edge cases
assert.strictEqual(shortest("Unknown Station", "Rajiv Chowk"), null);
assert.strictEqual(shortest("Rajiv Chowk", "Rajiv Chowk"), null);

console.log("INDEPENDENT NODE ROUTING TESTS: ALL PASSED (7/7 suites)");

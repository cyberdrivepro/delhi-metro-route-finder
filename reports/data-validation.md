# Data Validation Report

- **Dataset**: `delhi-metro.json` (checked `2026-12-24`)
- **Stations**: 275 unique stations, all coordinates within Delhi NCR bounds (`lat` 27.5–29.5, `lng` 76.0–78.5).
- **Lines**: 14 ordered line entries across 11 physical lines (`Pink Line` ring+spur, `Magenta Line`, `Blue Line` + separate `Blue Line (Branch)`).
- **Orphan Stations**: 0 (after fixing `Rapid Metro` to reference `"Sikanderpur (Rapid Metro)"`).
- **Walking Transfers (all 3 verified bidirectional)**:
  1. `Noida Sector 51` ↔ `Noida Sector 52`: 5 min
  2. `Dhaula Kuan` ↔ `Durgabai Deshmukh South Campus`: 8 min
  3. `Sikanderpur` ↔ `Sikanderpur (Rapid Metro)`: 3 min

## Reported Metadata vs. Line-List Discrepancies (Not Fabricated)

Following the rule *"do not silently fabricate missing metro connections"*, these discrepancies between `stations[].lines` metadata and `lines[].stations` arrays are preserved as reported by `validateMetroData()`:

1. `Inderlok`: metadata lists `["Red Line", "Green Line"]`; `Green Line` ordered array stops at `Ashok Park Main`.
2. `Madhuban Chowk`: metadata lists `["Red Line", "Magenta Line"]`; `Magenta Line (Majlis Park - Deepali Chowk)` ordered array omits it.
3. `Haiderpur Badli Mor`: metadata lists `["Yellow Line", "Magenta Line"]`; `Magenta Line (Majlis Park - Deepali Chowk)` ordered array omits it.
4. `Blue Line (Branch)` stations (`Vaishali`, `Kaushambi`, `Anand Vihar ISBT`, `Karkarduma`, `Preet Vihar`, `Nirman Vihar`, `Laxmi Nagar`, `Yamuna Bank`): station metadata uses `"Blue Line"` while `lines[]` keeps `"Blue Line (Branch)"` distinct.

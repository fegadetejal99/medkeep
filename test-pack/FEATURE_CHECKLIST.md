# MedKeep 1.3.2+ — Feature Test Matrix & Expected Outcomes

Use synthetic member **`QA Patient`** (Blood Group: `O+`, Age: `34`, Allergies: `Amoxicillin, Sulfa`, Emergency Contact: `QA Contact / 9876543210`).

---

## 1. Navigation & Global UI/UX
| ID | Feature | Steps | Expected Outcome | Red Flags (Fail If) |
|---|---|---|---|---|
| `TC-01` | Bottom Navigation | Launch app; tap `Today` → `Meds` → `Records` → `Emergency` | All 4 tabs switch smoothly; active tab uses teal pill indicator; no Offline-Only banner on main screens | Banner clutter on main screen, wrong tab highlighted, crash |
| `TC-02` | Top Bar & Icons | Inspect top bar on `Today` | Brand mark, `MedKeep`, active member subtitle, Users icon, and **crisp gear Settings icon** | Settings icon looks like a sun, misaligned buttons |
| `TC-03` | Vector Back/Chevron Icons | Open `Settings` → `Dose Reminders` and `Meds` → `Medicine history` | Crisp vector `ArrowBack` and `ChevronRight` icons (no raw Unicode `←` or `›`) | Blurry/mismatched arrows, missing touch feedback |

---

## 2. Today Screen & Batch Logging
| ID | Feature | Steps | Expected Outcome | Red Flags (Fail If) |
|---|---|---|---|---|
| `TC-04` | Hero Card & Progress Ring | View `Today` with 2 active Morning meds (0 taken) | Gradient teal hero shows `"2 doses left"`, `"2 active"`, ring shows `0/2 Taken` | Wrong count, ring clipped |
| `TC-05` | 7-Day Adherence Strip | Inspect 7-day strip on `Today` | 7 rounded tiles; last tile labeled **`Today`** (not cramped `"Now"`); % badge matches logs | Text wraps/clips under last tile |
| `TC-06` | Redundant Banner Hidden When Done | Log all doses for the day | Hero shows `"All doses done"` + `1/1` (or `N/N`); redundant green `"All doses completed"` banner is **hidden** | Duplicate completion banner pushes cards off screen |
| `TC-07` | Batch Logging (`Take all`) | Add 2 Morning meds; inspect `MORNING` header | **`Take all (2)`** chip appears; 1 tap logs both doses, deducts stock once each, updates ring | Duplicate log entries, stock deducted twice |
| `TC-08` | Singular / Plural Grammar | Add a med with `doseAmount = 1`, `unit = tablets` | Card displays **`1 tablet`** (singular), not `1 tablets` | `"1 tablets"` or `"All 1 doses"` |
| `TC-09` | Undo Dose | Tap **`Undo`** on a taken dose card | Dose returns to pending; stock restores accurately (no negative or inflated zero-stock bug) | Undo inflates stock above pre-dose balance |

---

## 3. Meds & Inventory
| ID | Feature | Steps | Expected Outcome | Red Flags (Fail If) |
|---|---|---|---|---|
| `TC-10` | Quick Action Pills | Open `Meds` tab | Unclipped rounded pills **`Medicine history`**, **`+ Scan prescription`**, scrollable **`Export`** dropdown (`PDF` / `CSV`) | Clipped pill labels like `"Medicine hist"` or `"Scan prescrip"` |
| `TC-11` | Course Status Filtering | Filter `List`, `Active`, `Archived`, `Low Stock`, `Paused`, `Upcoming`, `Completed` | Completed/future/paused meds do **not** inflate `Active (N)` count | Finished course still counted as Active |
| `TC-12` | Overflow Menu (`⋮`) | Tap vector `MoreVert` icon on a medicine card | Menu shows `Edit`, `Complete course` (if active), `Stop & archive` / `Restore`, `Delete` | Actions exposed outside `⋮` menu, hand-drawn dots |
| `TC-13` | Stop & Archive / Restore | Tap `⋮ → Stop & archive`, then check `Today` and `Archived (1)` → `Restore` | Archived med leaves `Today`, stops reminders, stays in History; restoring returns it cleanly | History deleted, reminders remain active |
| `TC-14` | Quick Refill Pack Chips | Tap `Refill +` on any active medicine | Dialog shows **`+10`**, **`+15`**, **`+30`**, **`+60`** chips; selecting `+30` adds 30 to stock | Missing `+60` chip or wrong stock balance |

---

## 4. Prescription Capture & Symptom-Based Prior Medicine Recall
| ID | Feature | Steps | Expected Outcome | Red Flags (Fail If) |
|---|---|---|---|---|
| `TC-15` | Prescription Entry w/ Symptoms & Meds | `Records → Prescriptions → +`: Doctor `Dr. QA`, Date today, select symptoms **`Fever`** + **`Headache`**, add inline medicine **`Paracetamol 500mg`** (`After food`), keep checkbox ON, save | Prescription AND linked medicine save atomically; toast confirms `"Saved prescription & 1 medicine(s)"` | Medicine not linked (`sourcePrescriptionId` missing) or duplicate saved |
| `TC-16` | Past-Date Prescription Default | Open `Add Prescription`, change Date to a past date (`2026-06-01`), add `Amoxicillin 500mg` with symptom **`Sore throat`** | Archive as history-only when checkbox is OFF — does **not** clutter `Today` schedule | Old prescription floods today's alarms |
| `TC-17` | History Screen Full-Screen UX | Open `Meds → Medicine history` | Solid white full-screen cards (no transparent popup), search bar, `Family` + member chips, **`Find by symptoms`** strip | Translucent dialog, missing `Back to medicines` button |
| `TC-18` | Symptom Recall Ranking | Tap **`Fever`** + **`Headache`** chips in `Medicine history` | Switches to ranked recall cards showing **`2/2 matched`**, `Dr. QA`, date, repeat count (`Recorded once` / `Prescribed 2×`), last dose logged, and amber safety disclaimer | Shows unrelated meds, missing doctor/date or disclaimer |
| `TC-19` | Allergy Warning Cross-Check | Tag `Amoxicillin 500mg` with `Sore throat`; tap **`Sore throat`** in `Medicine history` for `QA Patient` | Card stays **visible** with red border and banner **`Recorded allergy match: Amoxicillin`** | Conflicting medicine silently hidden or missing warning |
| `TC-20` | Member Isolation vs Family Mode | Add `Dolo 650mg` (`Fever`) to a second member; toggle `QA Patient` vs `Family` | Single-member mode shows only that member's records; `Family` mode shows both | Cross-member leakage in single-member mode |

---

## 5. Records & Blood Pressure Monitor
| ID | Feature | Steps | Expected Outcome | Red Flags (Fail If) |
|---|---|---|---|---|
| `TC-21` | Records Clean Cards | Open `Records → Prescriptions` with an attached image/PDF | Thumbnail preview card shows filename + `View` pill; no redundant `"File attached"` text | Duplicate `"File attached"` caption |
| `TC-22` | BP Auto-Context | Open `Records → BP → Log BP` | Context chip auto-selects by time-of-day (`Morning` `<12:00`, `Evening` `>=17:00`, else `Resting`) | Always hardcoded to wrong time of day |
| `TC-23` | BP Live Risk-Zone Chart | Log readings `115/74`, `126/78`, `145/92` | In-app BP trend chart displays **4 colored clinical zone bands** (green `<120`, amber `120–129`, orange `130–139`, red `140+`) | Plain gray-only background lines |
| `TC-24` | High-BP Alert & 15m Recheck | Type `150/95` in `Log BP` | Category pill shows `High (Stage 2)` in red + guidance banner with **`Recheck 15m`** button (schedules local reminder) | No alert or button on Stage 2 / Crisis reading |
| `TC-25` | BP Edit Preserves Timestamp | Edit an existing BP reading's notes | `measuredAtMs` stays unchanged; reading does not jump to "now" | Editing overwrites original timestamp |

---

## 6. Emergency Card & All 4 Color-Coded PDFs
| ID | Feature | Steps | Expected Outcome | Red Flags (Fail If) |
|---|---|---|---|---|
| `TC-26` | Emergency Medical ID Card | Open `Emergency` tab | Gradient card with blood group `O+`, red allergy box showing `Amoxicillin, Sulfa`, Quick Contacts with phone icon inside **`Call`**, active meds only | Expired/archived meds shown as active |
| `TC-27` | Blood Pressure PDF | Export BP PDF (`Records → BP → PDF`) | Teal gradient banner, 4 colored KPI stat cards, reading distribution bar, **clinical-zone trend chart**, zebra-striped table with colored status badges | Plain monochrome text/lines |
| `TC-28` | Medicine Inventory PDF | Export Meds PDF (`Meds → Export → Export PDF`) | Teal banner, 4 KPI cards (`Total`, `Active`, `Low Stock`, `Past / Paused`), grouped tables with colored status pills | Unstyled plain list |
| `TC-29` | Adherence & Stock PDF | Export Adherence PDF (`Records → Reports`) | Teal banner, adherence % KPI card + colored progress bar, missed-dose alerts (if any), green/amber `+`/`−` delta badges | Missing progress bar or delta colors |
| `TC-30` | Doctor Visit Summary PDF | Tap `Doctor Visit PDF` on `Emergency` | Profile KPI cards (`Blood Group`, `Age`, `Active Meds`, `Records`), color-coded Allergy callout, 2-col Quick Contacts, tables for Active Meds, Prescriptions (`F/U` badge), Labs, Vaccines (status badge) | Plain monochrome report or missing allergy alert |

---

## 7. Full-Screen Reminders, Smart Alerts & Settings
| ID | Feature | Steps | Expected Outcome | Red Flags (Fail If) |
|---|---|---|---|---|
| `TC-31` | Settings Grouped Layout | Open `Settings` | Clean grouped cards: `Dose Reminders & Alarms` with live **`OK` / `Check`** badge, **`Auto Backup Folder`**, `Backup & Restore`, `Cloud backup & sync` (OFF), `Family workspace`, `About` (`v1.3.2`) | Messy layout, stale version number |
| `TC-32` | Full-Screen Dose Reminders | Tap `Dose Reminders & Alarms` | **Full-screen** Material 3 screen (not popup): compact `Notifications OK` / `Exact Alarms OK` pills, master toggle, **all 4 slots visible**, snooze chips (`5m · 10m · 15m · 30m`), lock-screen privacy options | Legacy cramped AlertDialog popup |
| `TC-33` | Smart Follow-Up / Vaccine Alerts | Save a prescription with a future `followUpDateIso` or vaccine with future `nextDueDateIso` | Toast confirms alert scheduled (`"& follow-up alert"` / `"& due-date alert"`) | No confirmation or no alarm scheduled |
| `TC-34` | Auto Backup Folder | Tap `Auto Backup Folder` in `Settings` | Opens Android folder picker (`OpenDocumentTree`); persists URI & cycles `Daily / Weekly / Off` on subsequent taps | Crash or lost permission |
| `TC-35` | Cloud Backup Independence | Confirm `Cloud backup & sync` switch is **OFF** | Medicine catalog search, symptom recall, PDF exports, reminders, and local backups all still work fully | Any local feature blocked by backup toggle |
| `TC-36` | Share-Sheet Intent Filter | Share a PDF/image from Files/Gallery | **MedKeep** appears in the Android Share Sheet chooser | App missing from Share Sheet |

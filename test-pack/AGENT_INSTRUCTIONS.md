# MedKeep — AI Agent Test Pack Instructions

This folder contains everything an AI coding agent (or QA engineer) needs to systematically test **MedKeep 1.3.2+**, capture live evidence on an Android device/emulator, and compare actual behavior against documented expected outcomes.

---

## 1. Golden Safety Rules
1. **Never modify or delete real user records.** Create a dedicated synthetic family member (e.g., `QA Patient`) for destructive/write tests, and remove that synthetic member after testing (or use an isolated debug build).
2. **Always check exact labels** listed in [`expected-outcomes.json`](./expected-outcomes.json) — UI dumps (`uiautomator dump`) should match required strings verbatim.
3. **Always capture screenshots** when testing visual/layout changes (`adb exec-out screencap -p`). Inspect images directly for text clipping, FAB overlap, contrast, and alignment.
4. **Do not commit or push** test artifacts, screenshots, or synthetic data back to `main`.

---

## 2. Folder Contents
| File | Purpose |
|---|---|
| [`AGENT_INSTRUCTIONS.md`](./AGENT_INSTRUCTIONS.md) | Execution playbook for AI agents (you are here). |
| [`FEATURE_CHECKLIST.md`](./FEATURE_CHECKLIST.md) | Full manual/agent matrix: exact steps, synthetic inputs, expected outcomes, and red flags for every feature. |
| [`expected-outcomes.json`](./expected-outcomes.json) | Machine-readable expected labels, routes, BP zones, recall rules, PDF requirements, and automated commands. |
| [`run-checks.sh`](./run-checks.sh) | One-command runner for unit tests, APK build, and optional ADB device capture. |

---

## 3. Step-by-Step Agent Workflow

### Phase A — Automated Baseline
Run from the `medkeep/` repo root:
```bash
chmod +x test-pack/run-checks.sh
./test-pack/run-checks.sh
```
Verify:
- Exit code is `0`.
- Unit tests pass (including `PriorMedicineRecallEngineTest`, `SmartEventReminderPlannerTest`, `BpLcdReaderTest`, and `IncomingDocumentRouterTest`).
- Debug APK exists at `app/build/outputs/apk/debug/MedKeep-v*-debug.apk`.

### Phase B — Device / Emulator Setup
```bash
adb devices -l
```
If testing on a connected Android device/emulator:
```bash
./test-pack/run-checks.sh --install
```
Verify the app launches cleanly with `com.medkeep.app/.MainActivity` in focus and no crash in `logcat -d -s AndroidRuntime:E`.

### Phase C — Feature Execution & Comparison
1. Work through every section in [`FEATURE_CHECKLIST.md`](./FEATURE_CHECKLIST.md) using a synthetic member (`QA Patient`, allergies: `Amoxicillin, Sulfa`).
2. Compare UI state, text labels, calculations, and generated PDFs against [`expected-outcomes.json`](./expected-outcomes.json).
3. Capture screenshots into a temporary scratch folder (outside git) for:
   - `Today` (with pending doses & completed doses)
   - `Meds` (pills, filter chips, overflow menu)
   - `Medicine history` (default + active `Find by symptoms` recall results + allergy warning)
   - `Records` (Prescriptions, Lab Reports, Vaccines, BP chart with clinical zones, Reports)
   - `Emergency` (Medical ID card, Allergy banner, Quick Contacts `Call` button)
   - `Settings` (Alarm health pill, Auto Backup Folder, Cloud backup toggle)
   - `Dose Reminders` (full-screen layout with all 4 slots)
   - Generated PDFs (Blood Pressure, Medicine Inventory, Adherence & Stock, Doctor Visit Summary)

### Phase D — Required Report Format
When reporting results back to the user, output a concise table:

```markdown
| ID | Feature | Status (PASS/FAIL/SKIP) | Actual vs Expected | Evidence |
|---|---|---|---|---|
| TC-01 | Today Hero & Dose Card | PASS | Night card visible above fold, singular `1 tablet` | screenshot path |
```

Call out:
1. Any **label clipping**, **FAB overlap**, **raw Unicode arrows**, or **contrast issues**.
2. Any **crash / ANR / logcat error**.
3. Exact steps to reproduce every `FAIL`.

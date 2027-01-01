# MedKeep review, 1 January 2027

Baseline 3ea06c9 on Samsung SM-A366E, Android 17. The installed app and the workspace both identify as 1.1.0 (2) but their APK hashes differ. The isolated QA package uses the workspace source with a separate app ID, synthetic records and no cloud configuration. See device-baseline.txt for raw results. No real patient data is included.

## Findings and acceptance criteria

| Priority | Evidence and issue | Acceptance test |
|---|---|---|
| Critical | PrivacyErasureManager clears documents while DocumentStorage writes docs. Snooze preferences also remain. Both failures reproduced. | Erase synthetic data, reopen, verify files, preferences, keys, notifications, databases and work queues are clear. Report failures accurately. |
| Critical | BpScreen and CloudSyncService match patients by name. Two synthetic profiles with the same name did not retain separate readings. | Resolve by family and stable patient ID. Never guess ambiguous mappings. Test rename, same-name profiles, workspace changes and migration. |
| Critical | MedKeepBackup accepts a format-only object. MedKeepDatabase.restoreFromBackup deletes rows before unchecked inserts. Duplicate IDs were accepted. | Reject incomplete or inconsistent backups before replacement. Roll back any failed insert. Verify prior records survive. |
| High | Backup lost treatment dates, follow-up and the stock ledger. BackupPayload also excludes BP readings and attachment contents. | Version the format, preserve clinical and audit fields, handle older files explicitly and test restore on a clean device. |
| High | MedsScreen, TodayScreen and emergency information use the active flag. PendingDoseEvaluator applies dates. DoseReminderReceiver checks only the end date. TemporaryMedicineExpiryWorker changes Room while the UI reads legacy SQLite. | Use a shared date-aware course state across display, alerts, dose writes and summaries. Preserve historical adherence. Refresh at day changes. |
| High | Device database accepted expired, future and paused doses. DoseConfirmationManager forwards local doses without checking the schedule. | Validate member, date, status and slot at write time. Test stale notifications and idempotence. |
| High | MedKeepDatabase clamps deduction to zero then refunds a full dose. Reproduced at zero and fractional stock. | Record the actual stock change and reverse exactly that amount once. Avoid inferring completion from stock. |
| High | Take can write SQLite and Room. MedKeepViewModel.undoDose reverses SQLite only. | Verify take, undo, retake, restart and sync agree across storage and notifications. |
| High | EntryDialogs reconstructs medicine and prescription objects without their full metadata. Invalid dose input silently becomes 1. | Preserve unedited fields, expose course type and dates, validate numeric input and explain errors inline. |
| High | Editing BP changes measuredAtMs to the time of the edit. Reproduced. | Preserve measurement time unless deliberately edited. |
| Medium | Weekly adherence uses the same scheduled slots for all seven days. PendingDoseEvaluator computes per-day eligibility. | Match daily totals and reports for courses starting or ending midweek. |
| Medium | Lint reports four MissingPermission errors in MedicineNotificationHelper at lines 181, 214, 331 and 332, plus 81 warnings overall. Custom permission checks exist. | Verify denied and revoked permissions, handle posting failures and rerun lint. No crash was established by lint alone. |
| Medium | Active and inactive filters cannot distinguish future, paused, completed and taken today. The same version number identifies different binaries. | Show course dates and a distinct daily completion indicator. Provide a unique build identifier. |

## Scope limits

Database boundary tests exercise the storage layer directly. They do not prove every input is reachable through every screen. PDF checks verify generation and signature only. Existing JVM tests cover rule logic including OCR, cryptography and notification formatting. They do not verify physical camera capture, end-to-end sync or alert delivery. See README.md for release checks.

## Baseline totals

37 JVM checks passed. On the QA installation 19 of 33 instrumentation checks and 9 of 10 screen checks passed. The Meds tab showed Active (3) for a current, expired, future and paused course. Only one course was in its treatment window. The screen results are in screen-baseline.txt. The separate installed user app was checked through read-only navigation.

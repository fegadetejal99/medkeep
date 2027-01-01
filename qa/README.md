# MedKeep regression pack

Run `bash qa/run.sh` from the repository with one authorized Android device, JDK 17, Android SDK 36, Python 3 and cached Gradle dependencies. Keep the phone unlocked and leave it untouched during UI checks. Set ANDROID_SERIAL when multiple devices are present.

The runner builds a disposable copy under the system temporary directory. Only the SDK location is copied from local.properties. It resets **com.medkeep.app.review** on each run. The test instrumentation is compiled only into that separate APK. Use synthetic records only. The original application stays installed with its own storage. No cloud credentials or external recipients are required.

The device pack checks persistence, individual operations and invalid inputs. The screen checks use English labels and the accessibility tree. A failing check represents an unmet expectation. A fatal exception or a missing label interrupts that suite. Inspect results.txt in the printed build directory and the Gradle test report in app/build/reports/tests/testDebugUnitTest under that directory.

## Additional release checks

- Verify a course before its first day, on each boundary, after midnight, after reboot, after an extension and after pausing and resuming. Distinguish all doses taken today from a completed course. Keep history when a course ends.
- Compare Take, Undo, snooze, repeated taps, stale notifications, simultaneous caregivers and offline reconciliation across Today, Meds, pending sheet, notification actions, handoff, emergency summary and reports.
- Test notification permission allowed and denied, exact alarm access, device restart, time zone changes and delayed delivery.
- Switch between caregivers, assigned members and same-name profiles. Check edits, cancellation, deletion, accessibility labels, large text, rotation and keyboard visibility.
- Use synthetic PDF and image attachments. Verify open, replace, cancel, delete, backup, restore on a clean installation and erasure. Check malformed and older backups. Inspect CSV and PDF contents without sending files.
- Use a disposable staging workspace for invitation, revocation, multi-device sync, conflict resolution, sign-out and account deletion. Never use real patient records.

## 1.2.0 verification

The final runs passed 41 JVM tests, [39 Android checks](device-1.2.0.txt), [12 UI checks](screens-1.2.0.txt) and three catalog tests. Run the latter with `node --test qa/catalog.test.mjs`. The upgrade fixture reconstructs v4 by removing the new columns from a synthetic test database and requires a device with SQLite DROP COLUMN support. The production migration uses ADD COLUMN only. Lint completed with zero errors and 51 warnings.

The sample PDFs contain fabricated test data. The cloud function and SQL migration require a separate Supabase deployment. The live provider smoke tests used public example products only. The tests do not establish production cloud access control, actual reboot alert delivery or camera accuracy.

## 1.3.0 verification

45 JVM tests, [43 Android checks](device-1.3.0.txt), [14 screen checks](screens-1.3.0.txt) and seven Node tests passed. Run `node --test qa/*.test.mjs` with Node 24 or later. The test workspace uses synthetic data. The device checks turn backup off inside the isolated package, verify manual sync is blocked and search the bundled product index. The UI check enters a misspelled name and verifies that catalog results remain available. The original app upgrade retained the paused preference.

The HTTP contract checks stub Supabase. Live provider smoke checks cover an RxNorm ID and spelling search, not hosted account authorization. Staging deployment and multi-workspace access tests remain necessary.

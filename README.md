# MedKeep

Offline-first **Family Medicine & Prescription Companion** built with Kotlin, Jetpack Compose, Material 3, and local SQLite.

Designed for everyday families managing daily doses, refills, prescriptions, lab reports, vaccinations, and doctor-visit summaries for parents, kids, and yourself—with local tracking and optional cloud features.

## Version 1.3.1

In **Meds**, tap the three dots on a medicine and choose **Stop & archive** to end tracking. Confirm the medicine name and strength. Archived records no longer appear in the main list, scheduled doses, refill alerts or active medication summaries. Dose logs and stock are retained. Open **Meds → Archived → ⋮ → Restore** to return a record to the list. The original dates and tracking preference still apply. Zero stock alone does not stop a course.

SQLite v6 adds an optional archive date. Existing records start unarchived. The JSON backup preserves the archive date.

## Version 1.3.0

- **Settings → Cloud backup & sync** controls health record transfers. Turning it off keeps catalog lookup, account management and family invitations available. The former offline-only setting maps to backup off. Existing users keep their previous backup choice.
- **Meds → Add Medicine** searches the current profile's saved products and a limited snapshot of US [openFDA NDC](https://open.fda.gov/apis/drug/ndc/) records. The online catalog requires the [Supabase function](supabase/functions/api/README.md). It receives the medicine search text, independently of backup. Use manual entry to skip lookup. The catalog is incomplete, particularly for Indian brands.
- Review the exact label, form, ingredient strengths, route and manufacturer. Imported details can be corrected. Product selection clears dose and unit for explicit entry. The same lookup is available during prescription review.
- **Medicine history** filters local records by member, symptoms, record source and dates. Symptom queries stay local. Results describe past records and do not recommend treatment.

## Version 1.2.0

- In **Meds**, use **Complete course** for a finished course with no end date. Use Edit to correct the dates or undo manual completion. An inclusive last day keeps a course current through that day. Empty stock and completing today's doses do not close a course.
- **Medicine history** searches local records by recorded purpose, symptom, medicine, member, date and prescription details. Searches for doses taken require a dose log. Verify the selected family member before viewing results.
- **Add Medicine** supports multiple forms, editable administration units, treatment dates, symptoms and links to existing prescriptions. Online search uses the [backend](supabase/functions/api/README.md). Manual entry remains available offline. Review every imported field before saving.
- **Reports** share a paginated layout. See synthetic examples for [blood pressure](qa/samples/bp-qa.pdf), [medicines](qa/samples/meds-qa.pdf), [adherence](qa/samples/adherence-qa.pdf) and [doctor visits](qa/samples/summary-1-2027-01-01.pdf). The medicine export follows the visible search and filter. Swipe the action row for PDF and CSV.
- SQLite v5 retains existing IDs. Backup v3 adds dose deductions, course and purpose details, prescription follow-up and stock transactions. JSON backups still exclude attachment binaries and Room blood-pressure data. Keep backups private and retain original documents.

See [device regression instructions](qa/README.md) and the [pre-change audit](qa/REVIEW.md).

## Features

- **Family Profiles:** Switch in one tap between Self, Mother, Father, Spouse, and Kids. Store blood group, age, allergies, chronic conditions, primary doctor, and emergency contact.
- **Family Caregivers & Dose Attribution:** Add co-caregivers (spouse, siblings, adult children, or helpers/nurses), assign which family members they help manage, switch the active caregiver in one tap, record **who gave each dose** (`Logged by Priya (Sister)`) to prevent accidental double-dosing, and share a WhatsApp-ready **Care Handoff** summary.
- **Today's Doses & Auto Stock Countdown:** Log doses by time slot (`Morning`, `Afternoon`, `Evening`, `Night`, `As Needed`). Taking a dose automatically decrements stock and flags low inventory (e.g. `4 left - refill soon`). Undo accidental logs atomically.
- **7-Day Adherence & Streak:** Track daily completion dots and consecutive-day streaks directly on the Home screen.
- **Daily Dose Reminder Notifications:** Offline `AlarmManager` alerts for Morning, Afternoon, Evening, and Night with custom times, reboot persistence (`BOOT_COMPLETED`), Android 13+ permission handling, and a one-tap test alert. Only notifies when doses are still pending (and summarizes low-stock refills).
- **Offline JSON Backup & Restore:** Export and restore all family profiles, medicines, dose history, prescriptions, lab metadata, and vaccines via Android SAF.
- **Medicine Inventory & Instant Search:** Search medicines by name, strength, or doctor; filter chips (`All`, `Low Stock`, `Active`, `Paused`), days-left estimate, and one-tap quick refill (`+10`, `+15`, `+30`, or custom).
- **Records Vault:**
  - **Prescriptions:** Doctor name, clinic, diagnosis, notes, and attached PDFs or photos via Android Storage Access Framework (no broad storage permission required).
  - **Lab Reports:** Test name, lab name, key findings, and attached report PDFs/images with one-tap open.
  - **Vaccinations:** Immunization history with automatic `Overdue`, `Due Soon`, `Upcoming`, and `Completed` badges.
- **Emergency Summary Card & Printable Doctor-Visit PDF:**
  - High-clarity emergency card highlighting blood group, allergies, active medications, and one-tap dial for doctor & emergency contact.
  - **Doctor Visit PDF:** Generates an A4 summary PDF offline using Android's native `PdfDocument` API and shares it via `FileProvider`.
  - **Share Summary:** WhatsApp/SMS-ready plain-text summary.

## Tech Stack

- **Language:** Kotlin 2.3.20
- **UI:** Jetpack Compose + Material 3 (Compose BOM 2026.03.01)
- **Storage:** Local SQLite (`SQLiteOpenHelper` with foreign keys + atomic transactions) & app-private document vault
- **PDF Export:** Android `PdfDocument` + `FileProvider`
- **Target:** Android 8.0+ (`minSdk = 26`, `targetSdk = 36`)

## Build & Install (CLI)

Requirements: JDK 17 and Android SDK (`platforms/android-36`, `build-tools/36.1.0`, `platform-tools`).

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Install onto a USB/Wi-Fi connected phone
./gradlew installDebug
```

Debug APK output: `app/build/outputs/apk/debug/MedKeep-v1.3.1-debug.apk`.

## Project Structure

```text
app/src/main/kotlin/com/medkeep/app/
  MainActivity.kt              # Edge-to-edge host activity
  model/Models.kt              # Immutable domain models & enums
  domain/MedKeepRules.kt       # Stock countdown, vaccine status & summary rules
  data/
    MedKeepDatabase.kt         # SQLite schema, CRUD & atomic dose/stock transactions
    MedKeepRepository.kt       # Coroutine StateFlow repository
    DocumentStorage.kt         # SAF PDF/image import & FileProvider intents
  pdf/EmergencyPdfGenerator.kt # Native A4 Doctor-Visit PDF generator
  scanner/                     # On-device ML Kit OCR, PDF text extraction, parser & approval saver
  ui/
    MedKeepApp.kt              # Navigation bar, member switcher & Compose previews
    components/                # Reusable badges, chips, icons & member strip
    screens/                   # Today, Meds, Records, Emergency, Settings & PrescriptionScan screens
    dialogs/                   # Add/edit dialogs & in-app delete confirmations
    theme/                     # Material 3 teal color palette & typography
```

## Prescriptions & Document Storage

In **Records -> Prescriptions**, add prescriptions manually with doctor details, diagnosis, and attached photos or PDFs stored locally in private app storage. (Automatic OCR scanning UI is currently disabled.)

## Smart Medication Notifications & Connected Workflow

- **End-to-End Connected Pipeline**: `Prescription → Medicine Schedule → Reminder → Dose Confirmation → Stock Update → Adherence History → Health Reports`.
- **One-Tap Notification Actions**: Grouped per-member pending medicine notifications (`"Mother — 3 medicines pending"`) with individual **MARK TAKEN** and configurable **SNOOZE** (`10m / 15m / 30m`) actions that execute atomically in background `BroadcastReceiver`s even when the app process is closed.
- **Duplicate Prevention & Stock Ledger**: Deterministic dose identity `(medicine, member, date, slot)` prevents double-logging and double stock deduction; stock changes are recorded in `stock_transactions`.
- **In-App Pending Medicines Sheet**: Filterable bottom sheet (`All`, `Overdue`, `Due now`, `Upcoming`, `Completed`) with smart non-intrusive session triggers and persistent Today shortcut.
- **Notification Privacy**: Configurable `Full details`, `Medicine names only`, or `Private reminder` modes with lock-screen privacy protection.

## Architecture & Privacy

- **Local Databases**:
  - `MedKeepDatabase` (`medkeep.db`, SQLite v4): Authoritative local store for family profiles, medicines, dose logs, prescriptions, lab reports, vaccinations, caregivers, and the `stock_transactions` audit ledger.
  - `MedKeepRoomDatabase` (`medkeep_cloud.db`, Room): Stores BP readings, scheduled medicine reminder entities, and the `sync_outbox` queue for optional Supabase cloud sync.
- **On-Device OCR Privacy**: Prescription scanning uses Play Services ML Kit on-device; prescription photos/PDFs stay in private app storage and are never sent to external AI services.
- **Backup & Restore**: Full local `.json` export and restore in Settings.
- **Reports (`Records -> Reports`)**: Daily, weekly, and monthly adherence summaries, missed-dose counts, medicine-specific history, stock transaction ledger, and native CSV/PDF export.

## License

MIT

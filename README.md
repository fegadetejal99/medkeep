# MedKeep

Offline-first **Family Medicine & Prescription Companion** built with Kotlin, Jetpack Compose, Material 3, and local SQLite.

Designed for everyday families managing daily doses, refills, prescriptions, lab reports, vaccinations, and doctor-visit summaries for parents, kids, and yourself—with zero cloud accounts and zero tracking.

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

Debug APK output: `app/build/outputs/apk/debug/MedKeep-v1.0.0-debug.apk`.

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
  ui/
    MedKeepApp.kt              # Navigation bar, member switcher & Compose previews
    components/                # Reusable badges, chips, icons & member strip
    screens/                   # Today, Meds, Records & Emergency screens
    dialogs/                   # Add/edit dialogs & in-app delete confirmations
    theme/                     # Material 3 teal color palette & typography
```

## Privacy

All health data, prescriptions, and lab report PDFs stay locally on your device inside MedKeep's private app storage. Nothing is uploaded to any server.

## License

MIT

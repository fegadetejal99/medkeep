# MedKeep implementation and migration

1. Keep the existing Android Compose and Supabase architecture. Add server-side public product search with provider IDs and explicit review. Keep local manual entry available offline. Do not transmit symptoms to product providers. Keep Indian integrations disabled until access and redistribution terms are verified.
2. Extend the current SQLite medicines and dose logs in place. Preserve IDs and existing records. Keep catalog snapshots and purpose separate from prescribed quantity. Version JSON backups and reject incomplete restores before replacement. Preserve the stock ledger.
3. Update MedicineDialog, Meds and history with form-specific units, optional symptom details, date and member filtering. Use visible member IDs for local access and authenticated workspace policies for server records. Keep OCR results subject to review.
4. Apply shared course eligibility to reminders, Today, reports and writes. Fix stock reversals, BP identity and erasure. Do not infer an end date for old medicines.
5. Use one paginated PDF layout for clinical summaries, BP, adherence and medicines. Keep machine-readable CSV exports. Verify large records, long strings and empty data.
6. Run the regression pack and lint, verify an upgrade on the connected device without uninstalling the original app, then commit and push. No web or iOS client exists in this repository.

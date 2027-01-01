-- The authenticated medicines table remains the workspace medication record.
alter table public.medicines
  add column product_snapshot jsonb not null default '{}'::jsonb,
  add column symptoms text[] not null default '{}',
  add column reason_description text not null default '',
  add column prescription_status text check (prescription_status in ('Prescribed','Self-reported')),
  add column recorded_diagnosis text not null default '';
create index medicines_symptoms on public.medicines using gin(symptoms);
create index medicines_history on public.medicines(family_id,patient_id,start_date) where deleted_at is null;
-- Do not accept a patient from an unrelated family, even for members of both.
create policy medicines_patient_scope on public.medicines as restrictive for all to authenticated
using (exists (select 1 from public.patients p where p.id = medicines.patient_id
  and p.family_id = medicines.family_id and p.deleted_at is null))
with check (exists (select 1 from public.patients p where p.id = medicines.patient_id
  and p.family_id = medicines.family_id and p.deleted_at is null));

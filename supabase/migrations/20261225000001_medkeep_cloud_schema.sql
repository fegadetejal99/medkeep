-- MedKeep Cloud Schema (Multi-User Family Health Platform)
-- Complete PostgreSQL Migration: Tables, Indexes, RLS, Atomic RPCs, Audit Triggers, Storage, Realtime

CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC;
GRANT USAGE ON SCHEMA private TO authenticated;

-- 1. CORE TABLES
CREATE TABLE public.families (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name text NOT NULL CHECK (char_length(trim(name)) BETWEEN 1 AND 120),
    owner_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE RESTRICT,
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE INDEX idx_families_owner ON public.families (owner_id) WHERE deleted_at IS NULL;

CREATE TABLE public.family_members (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    role text NOT NULL CHECK (role IN ('OWNER', 'MEMBER')),
    display_name text NOT NULL CHECK (char_length(trim(display_name)) BETWEEN 1 AND 100),
    phone text NOT NULL DEFAULT '',
    assigned_patient_ids uuid[] NOT NULL DEFAULT '{}',
    fcm_token text,
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz,
    UNIQUE (family_id, user_id)
);
CREATE INDEX idx_family_members_family ON public.family_members (family_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_family_members_user ON public.family_members (user_id) WHERE deleted_at IS NULL;

CREATE TABLE public.family_invitations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    code_hash text NOT NULL UNIQUE,
    role text NOT NULL DEFAULT 'MEMBER' CHECK (role IN ('MEMBER')),
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    accepted_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    accepted_at timestamptz,
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE INDEX idx_family_invitations_family ON public.family_invitations (family_id);
CREATE INDEX idx_family_invitations_active ON public.family_invitations (code_hash)
    WHERE revoked_at IS NULL AND accepted_at IS NULL AND deleted_at IS NULL;

CREATE TABLE public.patients (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    linked_user_id uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    name text NOT NULL CHECK (char_length(trim(name)) BETWEEN 1 AND 120),
    relationship text NOT NULL DEFAULT 'OTHER'
        CHECK (relationship IN ('SELF', 'MOTHER', 'FATHER', 'SPOUSE', 'CHILD', 'OTHER')),
    age integer CHECK (age IS NULL OR age BETWEEN 0 AND 150),
    date_of_birth date,
    blood_group text NOT NULL DEFAULT 'Unknown'
        CHECK (blood_group IN ('Unknown', 'O+', 'O-', 'A+', 'A-', 'B+', 'B-', 'AB+', 'AB-')),
    notes text NOT NULL DEFAULT '',
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE INDEX idx_patients_family ON public.patients (family_id, updated_at DESC);
CREATE INDEX idx_patients_linked_user ON public.patients (linked_user_id) WHERE linked_user_id IS NOT NULL;

CREATE TABLE public.emergency_info (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    patient_id uuid NOT NULL UNIQUE REFERENCES public.patients(id) ON DELETE CASCADE,
    allergies text NOT NULL DEFAULT '',
    chronic_conditions text NOT NULL DEFAULT '',
    primary_doctor text NOT NULL DEFAULT '',
    doctor_phone text NOT NULL DEFAULT '',
    emergency_contact_name text NOT NULL DEFAULT '',
    emergency_contact_phone text NOT NULL DEFAULT '',
    insurance_info text NOT NULL DEFAULT '',
    notes text NOT NULL DEFAULT '',
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE INDEX idx_emergency_info_family ON public.emergency_info (family_id, updated_at DESC);

CREATE TABLE public.medicines (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    patient_id uuid NOT NULL REFERENCES public.patients(id) ON DELETE CASCADE,
    name text NOT NULL CHECK (char_length(trim(name)) BETWEEN 1 AND 160),
    strength text NOT NULL DEFAULT '',
    form text NOT NULL DEFAULT 'Tablet',
    dose_amount numeric(10,3) NOT NULL DEFAULT 1.0 CHECK (dose_amount > 0),
    unit text NOT NULL DEFAULT 'tablets',
    slots text[] NOT NULL DEFAULT ARRAY['MORNING']::text[],
    slot_times jsonb NOT NULL DEFAULT '{"MORNING":"08:00","AFTERNOON":"13:30","EVENING":"18:00","NIGHT":"21:00"}'::jsonb,
    instructions text NOT NULL DEFAULT 'After food',
    prescribed_by text NOT NULL DEFAULT '',
    treatment_type text NOT NULL DEFAULT 'REGULAR'
        CHECK (treatment_type IN ('REGULAR', 'TEMPORARY', 'PRN', 'ONE_TIME')),
    status text NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'PAUSED', 'COMPLETED')),
    start_date date NOT NULL DEFAULT CURRENT_DATE,
    end_date date,
    track_stock boolean NOT NULL DEFAULT true,
    refill_enabled boolean NOT NULL DEFAULT true,
    stock_count numeric(12,3) NOT NULL DEFAULT 0 CHECK (stock_count >= 0),
    refill_threshold numeric(12,3) NOT NULL DEFAULT 5 CHECK (refill_threshold >= 0),
    reminder_enabled boolean NOT NULL DEFAULT true,
    reminder_mode text NOT NULL DEFAULT 'NOTIFICATION'
        CHECK (reminder_mode IN ('NOTIFICATION', 'ALARM', 'NOTIFICATION_AND_ALARM')),
    alarm_sound_uri text,
    vibrate boolean NOT NULL DEFAULT true,
    snooze_minutes integer NOT NULL DEFAULT 10 CHECK (snooze_minutes BETWEEN 1 AND 120),
    repeat_unacked boolean NOT NULL DEFAULT false,
    max_repeats integer NOT NULL DEFAULT 3 CHECK (max_repeats BETWEEN 0 AND 10),
    notes text NOT NULL DEFAULT '',
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz,
    CHECK (end_date IS NULL OR end_date >= start_date)
);
CREATE INDEX idx_medicines_family ON public.medicines (family_id, updated_at DESC);
CREATE INDEX idx_medicines_patient ON public.medicines (family_id, patient_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_medicines_patient_fk ON public.medicines (patient_id);

CREATE TABLE public.dose_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    patient_id uuid NOT NULL REFERENCES public.patients(id) ON DELETE CASCADE,
    medicine_id uuid NOT NULL REFERENCES public.medicines(id) ON DELETE CASCADE,
    dose_slot_id text NOT NULL,
    dose_date date NOT NULL,
    slot text NOT NULL CHECK (slot IN ('MORNING', 'AFTERNOON', 'EVENING', 'NIGHT', 'AS_NEEDED')),
    dose_amount numeric(10,3) NOT NULL CHECK (dose_amount > 0),
    status text NOT NULL DEFAULT 'CONFIRMED' CHECK (status IN ('CONFIRMED', 'UNDONE')),
    taken_at timestamptz NOT NULL DEFAULT now(),
    taken_by_user_id uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    taken_by_name text NOT NULL DEFAULT '',
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE UNIQUE INDEX idx_dose_logs_unique_confirmed_slot
    ON public.dose_logs (family_id, dose_slot_id)
    WHERE deleted_at IS NULL AND status = 'CONFIRMED';
CREATE INDEX idx_dose_logs_family ON public.dose_logs (family_id, updated_at DESC);
CREATE INDEX idx_dose_logs_patient_date ON public.dose_logs (family_id, patient_id, dose_date DESC);
CREATE INDEX idx_dose_logs_medicine_fk ON public.dose_logs (medicine_id);
CREATE INDEX idx_dose_logs_patient_fk ON public.dose_logs (patient_id);

CREATE TABLE public.dose_events (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    patient_id uuid NOT NULL REFERENCES public.patients(id) ON DELETE CASCADE,
    medicine_id uuid NOT NULL REFERENCES public.medicines(id) ON DELETE CASCADE,
    dose_log_id uuid REFERENCES public.dose_logs(id) ON DELETE SET NULL,
    client_event_id uuid NOT NULL UNIQUE,
    dose_slot_id text NOT NULL,
    event_type text NOT NULL CHECK (event_type IN ('CONFIRMED', 'CONFLICT', 'UNDONE', 'SKIPPED', 'SNOOZED')),
    dose_amount numeric(10,3) NOT NULL CHECK (dose_amount > 0),
    recorded_by_user_id uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    recorded_by_name text NOT NULL DEFAULT '',
    occurred_at timestamptz NOT NULL DEFAULT now(),
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE INDEX idx_dose_events_family ON public.dose_events (family_id, occurred_at DESC);
CREATE INDEX idx_dose_events_slot ON public.dose_events (family_id, dose_slot_id);
CREATE INDEX idx_dose_events_patient_fk ON public.dose_events (patient_id);
CREATE INDEX idx_dose_events_medicine_fk ON public.dose_events (medicine_id);
CREATE INDEX idx_dose_events_dose_log_fk ON public.dose_events (dose_log_id) WHERE dose_log_id IS NOT NULL;

CREATE TABLE public.bp_readings (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    patient_id uuid NOT NULL REFERENCES public.patients(id) ON DELETE CASCADE,
    systolic integer NOT NULL CHECK (systolic BETWEEN 40 AND 300),
    diastolic integer NOT NULL CHECK (diastolic BETWEEN 20 AND 200),
    pulse integer CHECK (pulse IS NULL OR pulse BETWEEN 25 AND 250),
    measured_at timestamptz NOT NULL DEFAULT now(),
    context text NOT NULL DEFAULT 'RESTING'
        CHECK (context IN ('RESTING', 'MORNING', 'EVENING', 'AFTER_MEDICATION', 'EXERCISE', 'CLINIC', 'OTHER')),
    notes text NOT NULL DEFAULT '',
    recorded_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz,
    CHECK (systolic > diastolic)
);
CREATE INDEX idx_bp_readings_family ON public.bp_readings (family_id, updated_at DESC);
CREATE INDEX idx_bp_readings_patient_time ON public.bp_readings (family_id, patient_id, measured_at DESC)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_bp_readings_patient_fk ON public.bp_readings (patient_id);

CREATE TABLE public.vaccinations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    patient_id uuid NOT NULL REFERENCES public.patients(id) ON DELETE CASCADE,
    vaccine_name text NOT NULL CHECK (char_length(trim(vaccine_name)) BETWEEN 1 AND 160),
    dose_label text NOT NULL DEFAULT 'Dose 1',
    given_date date NOT NULL,
    next_due_date date,
    facility text NOT NULL DEFAULT '',
    notes text NOT NULL DEFAULT '',
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE INDEX idx_vaccinations_family ON public.vaccinations (family_id, updated_at DESC);
CREATE INDEX idx_vaccinations_patient_due ON public.vaccinations (family_id, patient_id, next_due_date)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_vaccinations_patient_fk ON public.vaccinations (patient_id);

CREATE TABLE public.documents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    patient_id uuid NOT NULL REFERENCES public.patients(id) ON DELETE CASCADE,
    doc_type text NOT NULL CHECK (doc_type IN ('PRESCRIPTION', 'LAB_REPORT', 'OTHER')),
    title text NOT NULL CHECK (char_length(trim(title)) BETWEEN 1 AND 200),
    provider_name text NOT NULL DEFAULT '',
    facility_name text NOT NULL DEFAULT '',
    document_date date NOT NULL DEFAULT CURRENT_DATE,
    summary_notes text NOT NULL DEFAULT '',
    notes text NOT NULL DEFAULT '',
    storage_path text,
    original_filename text NOT NULL DEFAULT '',
    mime_type text NOT NULL DEFAULT '',
    file_size_bytes bigint CHECK (file_size_bytes IS NULL OR file_size_bytes >= 0),
    sha256_hash text,
    created_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted_at timestamptz
);
CREATE INDEX idx_documents_family ON public.documents (family_id, updated_at DESC);
CREATE INDEX idx_documents_patient_type ON public.documents (family_id, patient_id, doc_type, document_date DESC)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_documents_patient_fk ON public.documents (patient_id);

CREATE TABLE public.activity_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    family_id uuid NOT NULL REFERENCES public.families(id) ON DELETE CASCADE,
    actor_user_id uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    actor_name text NOT NULL DEFAULT '',
    entity_type text NOT NULL,
    entity_id uuid NOT NULL,
    action text NOT NULL CHECK (action IN ('INSERT', 'UPDATE', 'DELETE', 'CONFLICT', 'REFILL', 'CONFIRMED', 'UNDONE')),
    summary text NOT NULL DEFAULT '',
    old_data jsonb,
    new_data jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_activity_logs_family_time ON public.activity_logs (family_id, created_at DESC);

-- 2. PRIVATE SECURITY DEFINER HELPERS (not exposed via Data API)
CREATE OR REPLACE FUNCTION private.user_family_ids()
RETURNS SETOF uuid LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
    SELECT fm.family_id
    FROM public.family_members fm
    WHERE fm.user_id = (SELECT auth.uid()) AND fm.deleted_at IS NULL;
$$;

CREATE OR REPLACE FUNCTION private.is_family_owner(p_family_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.family_members fm
        WHERE fm.family_id = p_family_id
          AND fm.user_id = (SELECT auth.uid())
          AND fm.role = 'OWNER'
          AND fm.deleted_at IS NULL
    );
$$;

CREATE OR REPLACE FUNCTION private.is_family_member(p_family_id uuid)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.family_members fm
        WHERE fm.family_id = p_family_id
          AND fm.user_id = (SELECT auth.uid())
          AND fm.deleted_at IS NULL
    );
$$;

CREATE OR REPLACE FUNCTION private.get_family_member_role(p_member_id uuid)
RETURNS text LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
    SELECT fm.role
    FROM public.family_members fm
    WHERE fm.id = p_member_id
      AND fm.family_id IN (SELECT private.user_family_ids());
$$;

REVOKE ALL ON FUNCTION private.user_family_ids() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.user_family_ids() TO authenticated;
REVOKE ALL ON FUNCTION private.is_family_owner(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_family_owner(uuid) TO authenticated;
REVOKE ALL ON FUNCTION private.is_family_member(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_family_member(uuid) TO authenticated;
REVOKE ALL ON FUNCTION private.get_family_member_role(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.get_family_member_role(uuid) TO authenticated;

-- 3. TIMESTAMP & AUDIT TRIGGERS
CREATE OR REPLACE FUNCTION public.trg_set_updated_at()
RETURNS trigger LANGUAGE plpgsql SET search_path = '' AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION public.trg_write_activity_log()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_family_id uuid;
    v_entity_id uuid;
    v_action text;
    v_actor uuid := (SELECT auth.uid());
    v_actor_name text := '';
    v_old jsonb := NULL;
    v_new jsonb := NULL;
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_family_id := NEW.family_id; v_entity_id := NEW.id; v_action := 'INSERT'; v_new := to_jsonb(NEW);
    ELSIF TG_OP = 'UPDATE' THEN
        v_family_id := NEW.family_id; v_entity_id := NEW.id;
        v_action := CASE WHEN OLD.deleted_at IS NULL AND NEW.deleted_at IS NOT NULL THEN 'DELETE' ELSE 'UPDATE' END;
        v_old := to_jsonb(OLD); v_new := to_jsonb(NEW);
    ELSE
        v_family_id := OLD.family_id; v_entity_id := OLD.id; v_action := 'DELETE'; v_old := to_jsonb(OLD);
    END IF;

    IF v_actor IS NOT NULL THEN
        SELECT fm.display_name INTO v_actor_name
        FROM public.family_members fm
        WHERE fm.family_id = v_family_id AND fm.user_id = v_actor AND fm.deleted_at IS NULL
        LIMIT 1;
    END IF;

    INSERT INTO public.activity_logs (family_id, actor_user_id, actor_name, entity_type, entity_id, action, summary, old_data, new_data)
    VALUES (
        v_family_id,
        v_actor,
        COALESCE(v_actor_name, ''),
        TG_TABLE_NAME,
        v_entity_id,
        v_action,
        format('%s %s', initcap(lower(v_action)), TG_TABLE_NAME),
        v_old,
        v_new
    );
    RETURN COALESCE(NEW, OLD);
END;
$$;

DO $$
DECLARE tbl text;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'families', 'family_members', 'family_invitations', 'patients', 'emergency_info',
        'medicines', 'dose_logs', 'dose_events', 'bp_readings', 'vaccinations', 'documents'
    ] LOOP
        EXECUTE format('CREATE TRIGGER set_updated_at_%I BEFORE UPDATE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.trg_set_updated_at();', tbl, tbl);
    END LOOP;
    FOREACH tbl IN ARRAY ARRAY[
        'family_members', 'patients', 'emergency_info', 'medicines', 'dose_logs', 'bp_readings', 'vaccinations', 'documents'
    ] LOOP
        EXECUTE format('CREATE TRIGGER audit_%I AFTER INSERT OR UPDATE OR DELETE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.trg_write_activity_log();', tbl, tbl);
    END LOOP;
END;
$$;

REVOKE ALL ON FUNCTION public.trg_write_activity_log() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_set_updated_at() FROM PUBLIC, anon, authenticated;

-- 4. EXPLICIT GRANTS + ROW-LEVEL SECURITY
REVOKE ALL ON TABLE
    public.families, public.family_members, public.family_invitations,
    public.patients, public.emergency_info, public.medicines, public.dose_logs,
    public.dose_events, public.bp_readings, public.vaccinations, public.documents, public.activity_logs
FROM PUBLIC, anon;

GRANT SELECT, UPDATE ON public.families TO authenticated;
GRANT SELECT, UPDATE, DELETE ON public.family_members TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.family_invitations TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON
    public.patients, public.emergency_info, public.medicines, public.dose_logs,
    public.bp_readings, public.vaccinations, public.documents
TO authenticated;
GRANT SELECT ON public.dose_events, public.activity_logs TO authenticated;

ALTER TABLE public.families ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.family_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.family_invitations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patients ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.emergency_info ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.medicines ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.dose_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.dose_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bp_readings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vaccinations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.activity_logs ENABLE ROW LEVEL SECURITY;

CREATE POLICY families_select ON public.families FOR SELECT TO authenticated
    USING (id IN (SELECT private.user_family_ids()));
CREATE POLICY families_update_owner ON public.families FOR UPDATE TO authenticated
    USING (private.is_family_owner(id))
    WITH CHECK (private.is_family_owner(id));

CREATE POLICY family_members_select ON public.family_members FOR SELECT TO authenticated
    USING (family_id IN (SELECT private.user_family_ids()));
CREATE POLICY family_members_update_self_or_owner ON public.family_members FOR UPDATE TO authenticated
    USING (user_id = (SELECT auth.uid()) OR private.is_family_owner(family_id))
    WITH CHECK (
        family_id IN (SELECT private.user_family_ids())
        AND (
            private.is_family_owner(family_id)
            OR (user_id = (SELECT auth.uid()) AND role = private.get_family_member_role(id))
        )
    );
CREATE POLICY family_members_delete_owner ON public.family_members FOR DELETE TO authenticated
    USING (private.is_family_owner(family_id) AND user_id <> (SELECT auth.uid()));

CREATE POLICY family_invitations_owner_all ON public.family_invitations FOR ALL TO authenticated
    USING (private.is_family_owner(family_id))
    WITH CHECK (private.is_family_owner(family_id));

DO $$
DECLARE tbl text;
BEGIN
    FOREACH tbl IN ARRAY ARRAY['patients', 'emergency_info', 'medicines', 'dose_logs', 'bp_readings', 'vaccinations', 'documents'] LOOP
        EXECUTE format('CREATE POLICY %I_select ON public.%I FOR SELECT TO authenticated USING (family_id IN (SELECT private.user_family_ids()));', tbl, tbl);
        EXECUTE format('CREATE POLICY %I_insert ON public.%I FOR INSERT TO authenticated WITH CHECK (family_id IN (SELECT private.user_family_ids()));', tbl, tbl);
        EXECUTE format('CREATE POLICY %I_update ON public.%I FOR UPDATE TO authenticated USING (family_id IN (SELECT private.user_family_ids())) WITH CHECK (family_id IN (SELECT private.user_family_ids()));', tbl, tbl);
        EXECUTE format('CREATE POLICY %I_delete ON public.%I FOR DELETE TO authenticated USING (family_id IN (SELECT private.user_family_ids()));', tbl, tbl);
    END LOOP;
END;
$$;

CREATE POLICY dose_events_select ON public.dose_events FOR SELECT TO authenticated
    USING (family_id IN (SELECT private.user_family_ids()));
CREATE POLICY activity_logs_select ON public.activity_logs FOR SELECT TO authenticated
    USING (family_id IN (SELECT private.user_family_ids()));

-- 5. ATOMIC RPCs
CREATE OR REPLACE FUNCTION public.create_family_workspace(p_name text, p_display_name text, p_phone text DEFAULT '')
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_family_id uuid;
BEGIN
    IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000'; END IF;
    INSERT INTO public.families (name, owner_id, created_by)
    VALUES (trim(p_name), v_uid, v_uid)
    RETURNING id INTO v_family_id;
    INSERT INTO public.family_members (family_id, user_id, role, display_name, phone, created_by)
    VALUES (v_family_id, v_uid, 'OWNER', trim(p_display_name), COALESCE(p_phone, ''), v_uid);
    RETURN v_family_id;
END;
$$;

CREATE OR REPLACE FUNCTION public.create_family_invitation(p_family_id uuid, p_expires_hours integer DEFAULT 72)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_code text;
    v_hash text;
    v_expires_at timestamptz;
    v_inv_id uuid;
BEGIN
    IF v_uid IS NULL OR NOT private.is_family_owner(p_family_id) THEN
        RAISE EXCEPTION 'Only family owners can create invitations' USING ERRCODE = '42501';
    END IF;
    IF p_expires_hours < 1 OR p_expires_hours > 720 THEN
        RAISE EXCEPTION 'Expiry hours must be between 1 and 720' USING ERRCODE = '22023';
    END IF;
    v_code := upper(encode(extensions.gen_random_bytes(4), 'hex'));
    v_hash := encode(extensions.digest(v_code, 'sha256'), 'hex');
    v_expires_at := now() + make_interval(hours => p_expires_hours);
    INSERT INTO public.family_invitations (family_id, code_hash, role, expires_at, created_by)
    VALUES (p_family_id, v_hash, 'MEMBER', v_expires_at, v_uid)
    RETURNING id INTO v_inv_id;
    RETURN jsonb_build_object('invitation_id', v_inv_id, 'code', v_code, 'expires_at', v_expires_at);
END;
$$;

CREATE OR REPLACE FUNCTION public.accept_family_invitation(p_invite_code text, p_display_name text, p_phone text DEFAULT '')
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_hash text;
    v_inv public.family_invitations%ROWTYPE;
BEGIN
    IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000'; END IF;
    v_hash := encode(extensions.digest(upper(trim(p_invite_code)), 'sha256'), 'hex');
    SELECT * INTO v_inv FROM public.family_invitations
    WHERE code_hash = v_hash AND revoked_at IS NULL AND accepted_at IS NULL AND deleted_at IS NULL AND expires_at > now()
    FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Invitation code is invalid, expired, or revoked' USING ERRCODE = '22023'; END IF;
    INSERT INTO public.family_members (family_id, user_id, role, display_name, phone, created_by)
    VALUES (v_inv.family_id, v_uid, v_inv.role, trim(p_display_name), COALESCE(p_phone, ''), v_uid)
    ON CONFLICT (family_id, user_id) DO UPDATE SET deleted_at = NULL, display_name = EXCLUDED.display_name, updated_at = now();
    UPDATE public.family_invitations SET accepted_by = v_uid, accepted_at = now() WHERE id = v_inv.id;
    RETURN v_inv.family_id;
END;
$$;

CREATE OR REPLACE FUNCTION public.record_confirmed_dose(
    p_family_id uuid, p_patient_id uuid, p_medicine_id uuid, p_dose_slot_id text,
    p_dose_date date, p_slot text, p_dose_amount numeric, p_client_event_id uuid,
    p_taken_at timestamptz DEFAULT now(), p_taken_by_name text DEFAULT ''
)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_med public.medicines%ROWTYPE;
    v_existing_event public.dose_events%ROWTYPE;
    v_existing_log public.dose_logs%ROWTYPE;
    v_actor_name text;
    v_new_log_id uuid;
    v_updated_stock numeric(12,3);
BEGIN
    IF v_uid IS NULL OR NOT private.is_family_member(p_family_id) THEN RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501'; END IF;
    SELECT * INTO v_existing_event FROM public.dose_events WHERE client_event_id = p_client_event_id;
    IF FOUND THEN
        SELECT stock_count INTO v_updated_stock FROM public.medicines WHERE id = p_medicine_id;
        RETURN jsonb_build_object('status', v_existing_event.event_type, 'idempotent_replay', true, 'dose_log_id', v_existing_event.dose_log_id, 'stock_count', v_updated_stock);
    END IF;
    SELECT * INTO v_med FROM public.medicines WHERE id = p_medicine_id AND family_id = p_family_id AND patient_id = p_patient_id AND deleted_at IS NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Medicine not found in family workspace' USING ERRCODE = 'P0002'; END IF;
    SELECT COALESCE(NULLIF(trim(p_taken_by_name), ''), fm.display_name, '') INTO v_actor_name
    FROM public.family_members fm WHERE fm.family_id = p_family_id AND fm.user_id = v_uid AND fm.deleted_at IS NULL LIMIT 1;
    SELECT * INTO v_existing_log FROM public.dose_logs WHERE family_id = p_family_id AND dose_slot_id = p_dose_slot_id AND status = 'CONFIRMED' AND deleted_at IS NULL FOR UPDATE;
    IF FOUND THEN
        INSERT INTO public.dose_events (family_id, patient_id, medicine_id, dose_log_id, client_event_id, dose_slot_id, event_type, dose_amount, recorded_by_user_id, recorded_by_name, occurred_at, metadata, created_by)
        VALUES (p_family_id, p_patient_id, p_medicine_id, v_existing_log.id, p_client_event_id, p_dose_slot_id, 'CONFLICT', p_dose_amount, v_uid, v_actor_name, p_taken_at,
                jsonb_build_object('existing_taken_by', v_existing_log.taken_by_name, 'existing_taken_at', v_existing_log.taken_at), v_uid);
        INSERT INTO public.activity_logs (family_id, actor_user_id, actor_name, entity_type, entity_id, action, summary, new_data)
        VALUES (p_family_id, v_uid, v_actor_name, 'dose_logs', v_existing_log.id, 'CONFLICT',
                format('Duplicate offline dose flagged for %s (already logged by %s)', v_med.name, v_existing_log.taken_by_name),
                jsonb_build_object('dose_slot_id', p_dose_slot_id, 'client_event_id', p_client_event_id));
        RETURN jsonb_build_object('status', 'CONFLICT', 'dose_log_id', v_existing_log.id, 'existing_taken_by', v_existing_log.taken_by_name, 'existing_taken_at', v_existing_log.taken_at, 'stock_count', v_med.stock_count);
    END IF;
    INSERT INTO public.dose_logs (family_id, patient_id, medicine_id, dose_slot_id, dose_date, slot, dose_amount, status, taken_at, taken_by_user_id, taken_by_name, created_by)
    VALUES (p_family_id, p_patient_id, p_medicine_id, p_dose_slot_id, p_dose_date, p_slot, p_dose_amount, 'CONFIRMED', p_taken_at, v_uid, v_actor_name, v_uid)
    RETURNING id INTO v_new_log_id;
    IF v_med.track_stock THEN
        UPDATE public.medicines SET stock_count = GREATEST(0, stock_count - p_dose_amount) WHERE id = v_med.id RETURNING stock_count INTO v_updated_stock;
    ELSE
        v_updated_stock := v_med.stock_count;
    END IF;
    INSERT INTO public.dose_events (family_id, patient_id, medicine_id, dose_log_id, client_event_id, dose_slot_id, event_type, dose_amount, recorded_by_user_id, recorded_by_name, occurred_at, created_by)
    VALUES (p_family_id, p_patient_id, p_medicine_id, v_new_log_id, p_client_event_id, p_dose_slot_id, 'CONFIRMED', p_dose_amount, v_uid, v_actor_name, p_taken_at, v_uid);
    RETURN jsonb_build_object('status', 'CONFIRMED', 'dose_log_id', v_new_log_id, 'stock_count', v_updated_stock);
END;
$$;

CREATE OR REPLACE FUNCTION public.undo_confirmed_dose(p_family_id uuid, p_dose_log_id uuid, p_client_event_id uuid)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_log public.dose_logs%ROWTYPE;
    v_med public.medicines%ROWTYPE;
    v_updated_stock numeric(12,3);
BEGIN
    IF v_uid IS NULL OR NOT private.is_family_member(p_family_id) THEN RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501'; END IF;
    IF EXISTS (SELECT 1 FROM public.dose_events WHERE client_event_id = p_client_event_id) THEN
        RETURN jsonb_build_object('status', 'ALREADY_UNDONE', 'idempotent_replay', true);
    END IF;
    SELECT * INTO v_log FROM public.dose_logs WHERE id = p_dose_log_id AND family_id = p_family_id AND deleted_at IS NULL FOR UPDATE;
    IF NOT FOUND OR v_log.status <> 'CONFIRMED' THEN RETURN jsonb_build_object('status', 'NOOP'); END IF;
    SELECT * INTO v_med FROM public.medicines WHERE id = v_log.medicine_id FOR UPDATE;
    UPDATE public.dose_logs SET status = 'UNDONE', deleted_at = now() WHERE id = v_log.id;
    IF v_med.track_stock THEN
        UPDATE public.medicines SET stock_count = stock_count + v_log.dose_amount WHERE id = v_med.id RETURNING stock_count INTO v_updated_stock;
    ELSE
        v_updated_stock := v_med.stock_count;
    END IF;
    INSERT INTO public.dose_events (family_id, patient_id, medicine_id, dose_log_id, client_event_id, dose_slot_id, event_type, dose_amount, recorded_by_user_id, created_by)
    VALUES (v_log.family_id, v_log.patient_id, v_log.medicine_id, v_log.id, p_client_event_id, v_log.dose_slot_id, 'UNDONE', v_log.dose_amount, v_uid, v_uid);
    RETURN jsonb_build_object('status', 'UNDONE', 'stock_count', v_updated_stock);
END;
$$;

REVOKE ALL ON FUNCTION public.create_family_workspace(text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_family_workspace(text, text, text) TO authenticated;
REVOKE ALL ON FUNCTION public.create_family_invitation(uuid, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_family_invitation(uuid, integer) TO authenticated;
REVOKE ALL ON FUNCTION public.accept_family_invitation(text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.accept_family_invitation(text, text, text) TO authenticated;
REVOKE ALL ON FUNCTION public.record_confirmed_dose(uuid, uuid, uuid, text, date, text, numeric, uuid, timestamptz, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.record_confirmed_dose(uuid, uuid, uuid, text, date, text, numeric, uuid, timestamptz, text) TO authenticated;
REVOKE ALL ON FUNCTION public.undo_confirmed_dose(uuid, uuid, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.undo_confirmed_dose(uuid, uuid, uuid) TO authenticated;

-- 6. PRIVATE STORAGE BUCKET (INSERT + SELECT + UPDATE + DELETE for upsert support)
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('medical-documents', 'medical-documents', false, 20971520, ARRAY['application/pdf', 'image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO NOTHING;

CREATE POLICY medical_docs_select ON storage.objects FOR SELECT TO authenticated
    USING (bucket_id = 'medical-documents' AND (storage.foldername(name))[1] IN (SELECT private.user_family_ids()::text));
CREATE POLICY medical_docs_insert ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'medical-documents' AND (storage.foldername(name))[1] IN (SELECT private.user_family_ids()::text));
CREATE POLICY medical_docs_update ON storage.objects FOR UPDATE TO authenticated
    USING (bucket_id = 'medical-documents' AND (storage.foldername(name))[1] IN (SELECT private.user_family_ids()::text))
    WITH CHECK (bucket_id = 'medical-documents' AND (storage.foldername(name))[1] IN (SELECT private.user_family_ids()::text));
CREATE POLICY medical_docs_delete ON storage.objects FOR DELETE TO authenticated
    USING (bucket_id = 'medical-documents' AND (storage.foldername(name))[1] IN (SELECT private.user_family_ids()::text));

-- 7. REALTIME
ALTER PUBLICATION supabase_realtime ADD TABLE
    public.patients, public.emergency_info, public.medicines, public.dose_logs,
    public.dose_events, public.bp_readings, public.vaccinations, public.documents, public.activity_logs;

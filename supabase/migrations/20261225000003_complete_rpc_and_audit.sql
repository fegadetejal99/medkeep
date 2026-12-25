-- MedKeep RPC & Audit Enhancements:
-- Vault fingerprint verification, invitation listing/revocation, stock warnings, explicit CONFIRMED/UNDONE logs.

CREATE OR REPLACE FUNCTION public.set_family_vault_fingerprint(p_family_id uuid, p_fingerprint text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
BEGIN
    IF v_uid IS NULL OR NOT private.is_family_owner(p_family_id) THEN
        RAISE EXCEPTION 'Only family owners can set the vault fingerprint' USING ERRCODE = '42501';
    END IF;
    UPDATE public.families
    SET vault_fingerprint = upper(trim(p_fingerprint))
    WHERE id = p_family_id;
END;
$$;

CREATE OR REPLACE FUNCTION public.list_family_invitations(p_family_id uuid)
RETURNS TABLE(id uuid, expires_at timestamptz, revoked_at timestamptz, accepted_at timestamptz, created_at timestamptz)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
BEGIN
    IF v_uid IS NULL OR NOT private.is_family_owner(p_family_id) THEN
        RAISE EXCEPTION 'Only family owners can view invitations' USING ERRCODE = '42501';
    END IF;
    RETURN QUERY
    SELECT fi.id, fi.expires_at, fi.revoked_at, fi.accepted_at, fi.updated_at
    FROM public.family_invitations fi
    WHERE fi.family_id = p_family_id AND fi.deleted_at IS NULL
    ORDER BY fi.updated_at DESC
    LIMIT 50;
END;
$$;

CREATE OR REPLACE FUNCTION public.revoke_family_invitation(p_invitation_id uuid)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_family_id uuid;
BEGIN
    SELECT family_id INTO v_family_id FROM public.family_invitations WHERE id = p_invitation_id AND deleted_at IS NULL;
    IF v_family_id IS NULL THEN RETURN false; END IF;
    IF v_uid IS NULL OR NOT private.is_family_owner(v_family_id) THEN
        RAISE EXCEPTION 'Only family owners can revoke invitations' USING ERRCODE = '42501';
    END IF;
    UPDATE public.family_invitations SET revoked_at = now() WHERE id = p_invitation_id AND accepted_at IS NULL;
    RETURN true;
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
    v_stock_insufficient boolean := false;
    v_low_stock boolean := false;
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
                format('Duplicate offline dose flagged (already logged by %s)', v_existing_log.taken_by_name),
                jsonb_build_object('dose_slot_id', p_dose_slot_id, 'client_event_id', p_client_event_id));
        RETURN jsonb_build_object('status', 'CONFLICT', 'dose_log_id', v_existing_log.id, 'existing_taken_by', v_existing_log.taken_by_name, 'existing_taken_at', v_existing_log.taken_at, 'stock_count', v_med.stock_count);
    END IF;
    INSERT INTO public.dose_logs (family_id, patient_id, medicine_id, dose_slot_id, dose_date, slot, dose_amount, status, taken_at, taken_by_user_id, taken_by_name, created_by)
    VALUES (p_family_id, p_patient_id, p_medicine_id, p_dose_slot_id, p_dose_date, p_slot, p_dose_amount, 'CONFIRMED', p_taken_at, v_uid, v_actor_name, v_uid)
    RETURNING id INTO v_new_log_id;
    IF v_med.track_stock THEN
        v_stock_insufficient := v_med.stock_count < p_dose_amount;
        UPDATE public.medicines SET stock_count = GREATEST(0, stock_count - p_dose_amount) WHERE id = v_med.id RETURNING stock_count INTO v_updated_stock;
        v_low_stock := v_med.refill_enabled AND v_updated_stock <= v_med.refill_threshold;
    ELSE
        v_updated_stock := v_med.stock_count;
    END IF;
    INSERT INTO public.dose_events (family_id, patient_id, medicine_id, dose_log_id, client_event_id, dose_slot_id, event_type, dose_amount, recorded_by_user_id, recorded_by_name, occurred_at, created_by)
    VALUES (p_family_id, p_patient_id, p_medicine_id, v_new_log_id, p_client_event_id, p_dose_slot_id, 'CONFIRMED', p_dose_amount, v_uid, v_actor_name, p_taken_at, v_uid);
    INSERT INTO public.activity_logs (family_id, actor_user_id, actor_name, entity_type, entity_id, action, summary, new_data)
    VALUES (p_family_id, v_uid, v_actor_name, 'dose_logs', v_new_log_id, 'CONFIRMED',
            format('Confirmed %s dose', p_slot),
            jsonb_build_object('dose_date', p_dose_date, 'low_stock', v_low_stock, 'stock_count', v_updated_stock));
    RETURN jsonb_build_object('status', 'CONFIRMED', 'dose_log_id', v_new_log_id, 'stock_count', v_updated_stock, 'low_stock', v_low_stock, 'stock_insufficient', v_stock_insufficient);
END;
$$;

CREATE OR REPLACE FUNCTION public.undo_confirmed_dose(p_family_id uuid, p_dose_log_id uuid, p_client_event_id uuid)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_log public.dose_logs%ROWTYPE;
    v_med public.medicines%ROWTYPE;
    v_actor_name text := '';
    v_updated_stock numeric(12,3);
BEGIN
    IF v_uid IS NULL OR NOT private.is_family_member(p_family_id) THEN RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501'; END IF;
    IF EXISTS (SELECT 1 FROM public.dose_events WHERE client_event_id = p_client_event_id) THEN
        RETURN jsonb_build_object('status', 'ALREADY_UNDONE', 'idempotent_replay', true);
    END IF;
    SELECT * INTO v_log FROM public.dose_logs WHERE id = p_dose_log_id AND family_id = p_family_id AND deleted_at IS NULL FOR UPDATE;
    IF NOT FOUND OR v_log.status <> 'CONFIRMED' THEN RETURN jsonb_build_object('status', 'NOOP'); END IF;
    SELECT * INTO v_med FROM public.medicines WHERE id = v_log.medicine_id FOR UPDATE;
    SELECT COALESCE(fm.display_name, '') INTO v_actor_name FROM public.family_members fm WHERE fm.family_id = p_family_id AND fm.user_id = v_uid AND fm.deleted_at IS NULL LIMIT 1;
    UPDATE public.dose_logs SET status = 'UNDONE', deleted_at = now() WHERE id = v_log.id;
    IF v_med.track_stock THEN
        UPDATE public.medicines SET stock_count = stock_count + v_log.dose_amount WHERE id = v_med.id RETURNING stock_count INTO v_updated_stock;
    ELSE
        v_updated_stock := v_med.stock_count;
    END IF;
    INSERT INTO public.dose_events (family_id, patient_id, medicine_id, dose_log_id, client_event_id, dose_slot_id, event_type, dose_amount, recorded_by_user_id, recorded_by_name, created_by)
    VALUES (v_log.family_id, v_log.patient_id, v_log.medicine_id, v_log.id, p_client_event_id, v_log.dose_slot_id, 'UNDONE', v_log.dose_amount, v_uid, v_actor_name, v_uid);
    INSERT INTO public.activity_logs (family_id, actor_user_id, actor_name, entity_type, entity_id, action, summary, new_data)
    VALUES (p_family_id, v_uid, v_actor_name, 'dose_logs', v_log.id, 'UNDONE',
            format('Undid %s dose', v_log.slot),
            jsonb_build_object('dose_date', v_log.dose_date, 'stock_count', v_updated_stock));
    RETURN jsonb_build_object('status', 'UNDONE', 'stock_count', v_updated_stock);
END;
$$;

REVOKE ALL ON FUNCTION public.set_family_vault_fingerprint(uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.set_family_vault_fingerprint(uuid, text) TO authenticated;
REVOKE ALL ON FUNCTION public.list_family_invitations(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.list_family_invitations(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.revoke_family_invitation(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.revoke_family_invitation(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.record_confirmed_dose(uuid, uuid, uuid, text, date, text, numeric, uuid, timestamptz, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.record_confirmed_dose(uuid, uuid, uuid, text, date, text, numeric, uuid, timestamptz, text) TO authenticated;
REVOKE ALL ON FUNCTION public.undo_confirmed_dose(uuid, uuid, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.undo_confirmed_dose(uuid, uuid, uuid) TO authenticated;

-- Fix cascade-delete audit trigger failure during family/data erasure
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
        IF NOT EXISTS (SELECT 1 FROM public.families WHERE id = v_family_id) THEN
            RETURN OLD;
        END IF;
    END IF;

    IF v_actor IS NOT NULL THEN
        SELECT fm.display_name INTO v_actor_name
        FROM public.family_members fm
        WHERE fm.family_id = v_family_id AND fm.user_id = v_actor AND fm.deleted_at IS NULL
        LIMIT 1;
    END IF;

    INSERT INTO public.activity_logs (family_id, actor_user_id, actor_name, entity_type, entity_id, action, summary, old_data, new_data)
    VALUES (
        v_family_id, v_actor, COALESCE(v_actor_name, ''), TG_TABLE_NAME, v_entity_id,
        v_action, format('%s %s', initcap(lower(v_action)), TG_TABLE_NAME), v_old, v_new
    );
    RETURN COALESCE(NEW, OLD);
END;
$$;
REVOKE ALL ON FUNCTION public.trg_write_activity_log() FROM PUBLIC, anon, authenticated;

-- MedKeep Privacy, Zero-Knowledge Fingerprint & Compliance Data Erasure Migration

ALTER TABLE public.families
    ADD COLUMN IF NOT EXISTS vault_fingerprint text;

CREATE TABLE IF NOT EXISTS public.data_erasure_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL,
    scope text NOT NULL CHECK (scope IN ('USER_DATA', 'FAMILY_WORKSPACE', 'FULL_ACCOUNT')),
    status text NOT NULL DEFAULT 'COMPLETED' CHECK (status IN ('REQUESTED', 'COMPLETED')),
    deleted_counts jsonb NOT NULL DEFAULT '{}'::jsonb,
    requested_at timestamptz NOT NULL DEFAULT now(),
    completed_at timestamptz
);
CREATE INDEX IF NOT EXISTS idx_data_erasure_user ON public.data_erasure_requests (user_id, requested_at DESC);

REVOKE ALL ON TABLE public.data_erasure_requests FROM PUBLIC, anon;
GRANT SELECT ON TABLE public.data_erasure_requests TO authenticated;
ALTER TABLE public.data_erasure_requests ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS data_erasure_select_own ON public.data_erasure_requests;
CREATE POLICY data_erasure_select_own ON public.data_erasure_requests
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()));

CREATE OR REPLACE FUNCTION public.request_data_erasure(p_erase_owned_families boolean DEFAULT true)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_families_deleted integer := 0;
    v_memberships_deleted integer := 0;
    v_logs_anonymized integer := 0;
    v_req_id uuid;
    v_scope text := CASE WHEN p_erase_owned_families THEN 'FAMILY_WORKSPACE' ELSE 'USER_DATA' END;
    v_now timestamptz := now();
    v_counts jsonb;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '28000';
    END IF;

    IF p_erase_owned_families THEN
        DELETE FROM public.families WHERE owner_id = v_uid;
        GET DIAGNOSTICS v_families_deleted = ROW_COUNT;
    END IF;

    DELETE FROM public.family_members WHERE user_id = v_uid;
    GET DIAGNOSTICS v_memberships_deleted = ROW_COUNT;

    UPDATE public.activity_logs
    SET actor_user_id = NULL, actor_name = '[erased]'
    WHERE actor_user_id = v_uid;
    GET DIAGNOSTICS v_logs_anonymized = ROW_COUNT;

    v_counts := jsonb_build_object(
        'families_deleted', v_families_deleted,
        'memberships_removed', v_memberships_deleted,
        'activity_logs_anonymized', v_logs_anonymized
    );

    INSERT INTO public.data_erasure_requests (user_id, scope, status, deleted_counts, requested_at, completed_at)
    VALUES (v_uid, v_scope, 'COMPLETED', v_counts, v_now, v_now)
    RETURNING id INTO v_req_id;

    RETURN jsonb_build_object(
        'request_id', v_req_id,
        'scope', v_scope,
        'status', 'COMPLETED',
        'deleted_counts', v_counts,
        'completed_at', v_now
    );
END;
$$;

REVOKE ALL ON FUNCTION public.request_data_erasure(boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.request_data_erasure(boolean) TO authenticated;

// Supabase Edge Function: notify-family
// Triggered by a PostgreSQL webhook on activity_logs INSERT to fan out FCM alerts
// to other members in the same family workspace (no service keys ever ship in Android).

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

Deno.serve(async (req) => {
  try {
    const payload = await req.json();
    const record = payload?.record;
    if (!record?.family_id) {
      return new Response(JSON.stringify({ ok: false, reason: "Missing record" }), { status: 400 });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    const fcmServerKey = Deno.env.get("FCM_LEGACY_OR_OAUTH_TOKEN") ?? "";
    const fcmProjectId = Deno.env.get("FCM_PROJECT_ID") ?? "";

    const admin = createClient(supabaseUrl, serviceKey);
    const { data: members, error } = await admin
      .from("family_members")
      .select("user_id, fcm_token, display_name")
      .eq("family_id", record.family_id)
      .is("deleted_at", null);

    if (error) throw error;

    const targets = (members ?? []).filter(
      (m) => m.fcm_token && m.user_id !== record.actor_user_id
    );

    if (!fcmServerKey || !fcmProjectId || targets.length === 0) {
      return new Response(
        JSON.stringify({ ok: true, notified: 0, reason: "No FCM targets or credentials configured" }),
        { headers: { "Content-Type": "application/json" } }
      );
    }

    let sent = 0;
    for (const target of targets) {
      const resp = await fetch(`https://fcm.googleapis.com/v1/projects/${fcmProjectId}/messages:send`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${fcmServerKey}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          message: {
            token: target.fcm_token,
            notification: {
              title: "MedKeep Family Update",
              body: `${record.actor_name || "A caregiver"}: ${record.summary}`,
            },
            data: {
              family_id: String(record.family_id),
              entity_type: String(record.entity_type ?? ""),
              entity_id: String(record.entity_id ?? ""),
            },
          },
        }),
      });
      if (resp.ok) sent += 1;
    }

    return new Response(JSON.stringify({ ok: true, notified: sent }), {
      headers: { "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ ok: false, error: String(err) }), { status: 500 });
  }
});

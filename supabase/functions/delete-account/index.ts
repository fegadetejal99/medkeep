// Supabase Edge Function: delete-account
// Full GDPR/DPDP account erasure: deletes owned Storage objects, executes database erasure,
// and deletes the caller's auth.users identity (service key stays server-side only).

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405 });
  }
  try {
    const authHeader = req.headers.get("Authorization") ?? "";
    const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!;
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

    const userClient = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: authHeader } },
    });
    const { data: userData, error: userErr } = await userClient.auth.getUser();
    if (userErr || !userData?.user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401 });
    }
    const uid = userData.user.id;
    const body = await req.json().catch(() => ({}));
    const eraseOwnedFamilies = body?.erase_owned_families !== false;

    const admin = createClient(supabaseUrl, serviceKey);

    if (eraseOwnedFamilies) {
      const { data: ownedFamilies } = await admin
        .from("families")
        .select("id")
        .eq("owner_id", uid);

      for (const fam of ownedFamilies ?? []) {
        const { data: docs } = await admin
          .from("documents")
          .select("storage_path")
          .eq("family_id", fam.id)
          .not("storage_path", "is", null);

        const paths = (docs ?? []).map((d) => d.storage_path).filter(Boolean) as string[];
        if (paths.length > 0) {
          await admin.storage.from("medical-documents").remove(paths);
        }
      }
    }

    const { data: receipt, error: rpcErr } = await userClient.rpc("request_data_erasure", {
      p_erase_owned_families: eraseOwnedFamilies,
    });
    if (rpcErr) throw rpcErr;

    const { error: delErr } = await admin.auth.admin.deleteUser(uid);
    if (delErr) throw delErr;

    return new Response(
      JSON.stringify({ ok: true, account_deleted: true, receipt }),
      { headers: { "Content-Type": "application/json" } }
    );
  } catch (err) {
    return new Response(JSON.stringify({ ok: false, error: String(err) }), { status: 500 });
  }
});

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
      const pageSize = 500;
      for (let familyOffset = 0; ; familyOffset += pageSize) {
        const { data: ownedFamilies, error: familiesErr } = await admin
          .from("families")
          .select("id")
          .eq("owner_id", uid)
          .range(familyOffset, familyOffset + pageSize - 1);
        if (familiesErr) throw familiesErr;

        const families = ownedFamilies ?? [];
        for (const fam of families) {
          for (let documentOffset = 0; ; documentOffset += pageSize) {
            const { data: docs, error: docsErr } = await admin
              .from("documents")
              .select("storage_path")
              .eq("family_id", fam.id)
              .not("storage_path", "is", null)
              .range(documentOffset, documentOffset + pageSize - 1);
            if (docsErr) throw docsErr;

            const documents = docs ?? [];
            const paths = documents.map((d) => d.storage_path).filter(Boolean) as string[];
            for (let i = 0; i < paths.length; i += 100) {
              const { error: storageErr } = await admin
                .storage.from("medical-documents")
                .remove(paths.slice(i, i + 100));
              if (storageErr) throw storageErr;
            }
            if (documents.length < pageSize) break;
          }
        }
        if (families.length < pageSize) break;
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

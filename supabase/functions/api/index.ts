import { search, byId, normalize } from "./catalog.mjs"

const forms = "Tablet|Capsule|Syrup|Oral suspension|Oral solution|Drops|Injection|Cream|Ointment|Gel|Inhaler|Nebulizer solution|Powder|Sachet|Suppository|Transdermal patch|Nasal spray|Eye drops|Ear drops|Lotion|Other".split("|")
const symptoms = "Fever|Headache|Cough|Cold|Sore throat|Body pain|Back pain|Joint pain|Acidity|Stomach pain|Nausea|Vomiting|Diarrhea|Allergy|Skin irritation|Itching|Fatigue|Other".split("|")
const aliases:Record<string,string> = {"high temperature":"fever","head pain":"headache","body ache":"body pain","heartburn":"acidity","common cold":"cold"}
const reply = (value:unknown,status=200) => Response.json(value,{status,headers:{"cache-control":"private, no-store"}})
const error = (status:number,message:string) => reply({error:message},status)
const uuid = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i
const fields = ["name","form","unit","dose_amount","slots","strength","instructions","start_date","end_date","reason_description","recorded_diagnosis","symptoms","prescription_status","product_snapshot"]
Deno.serve(async req => {
  try {
    const url = new URL(req.url)
    const path = url.pathname.replace(/^.*?\/api\//,"")
    const params = url.searchParams
    const q = params.get("q")?.trim() || ""
    const page = Number(params.get("page") || 0)
    if (!Number.isInteger(page) || page < 0 || page > 200) return error(400,"Invalid page")
    if (req.method==="GET") {
      if (path==="medicines/search") return reply(await search(q,page))
      if (path==="medicine-forms") return reply(forms)
      if (path==="symptoms" || path==="symptoms/search") {
        const key = normalize(q)
        return reply(symptoms.filter(s=>normalize(s).includes(aliases[key] || key)))
      }
      const match=path.match(/^medicines\/([a-z0-9-]+)(?:\/(ingredients|aliases))?$/i)
      if(match) {
        const item=await byId(match[1])
        if (!item) return error(404,"Search again to refresh this result")
        return reply(match[2] ? item[match[2]] : item)
      }
    }
    const auth=req.headers.get("authorization") || ""
    if (!auth.startsWith("Bearer ")) return error(401,"Sign in required")
    const headers={Authorization:auth,apikey:Deno.env.get("SUPABASE_ANON_KEY")!,
      "Content-Type":"application/json",Prefer:"return=representation"}
    const base=Deno.env.get("SUPABASE_URL")!
    const user=await fetch(base+"/auth/v1/user",{headers})
    if (!user.ok) return error(401,"Sign in required")
    const family=params.get("workspaceId") || ""
    const patient=params.get("familyMemberId") || ""
    if (!uuid.test(family) || !uuid.test(patient)) return error(400,"Workspace and patient IDs required")
    const query=new URLSearchParams({family_id:"eq."+family,patient_id:"eq."+patient,deleted_at:"is.null"})
    let body:string|undefined
    if(path==="medication-history/search" && req.method==="GET") {
      const symptom=normalize(params.get("symptom")||"")
      if(symptom) {
        const label=symptoms.find(s=>normalize(s)===(aliases[symptom] || symptom))
        if (!label) return error(400,"Unknown symptom")
        query.set("symptoms","cs.{"+label+"}")
      }
      const status=params.get("prescriptionStatus")
      if(status) {
        if (!["Prescribed","Self-reported"].includes(status)) return error(400,"Invalid prescription status")
        query.set("prescription_status","eq."+status)
      }
      if(params.get("from") && params.get("to") && params.get("from")! > params.get("to")!) return error(400,"Invalid date range")
      for(const key of ["from","to"]) {
        const d=params.get(key)
        if(!d) continue
        if(!/^\d{4}-\d{2}-\d{2}$/.test(d)) return error(400,"Invalid date")
        query.append("start_date",(key==="from"?"gte.":"lte.")+d)
      }
      query.set("limit","25")
      query.set("offset",String(page*25))
      query.set("order","start_date.desc,id.asc")
    } else if ((req.method==="POST" && ["medicines/custom","medication-records"].includes(path)) ||
               (req.method==="PATCH" && path.startsWith("medication-records/"))) {
      const raw=await req.text()
      if(raw.length>32768) return error(413,"Record too large")
      const input=JSON.parse(raw)
      if(!input || typeof input!=="object" || Array.isArray(input) ||
        Object.keys(input).some(k=>!fields.includes(k))) return error(400,"Invalid record")
      if ("dose_amount" in input && (!Number.isFinite(input.dose_amount) || input.dose_amount<=0)) return error(400,"Invalid dose")
      if (["name","form","unit"].some(k=>k in input && (typeof input[k]!=="string" || !input[k].trim()))) return error(400,"Invalid details")
      if ("slots" in input && (!Array.isArray(input.slots) || !input.slots.length ||
        input.slots.some((slot:string)=>!["MORNING","AFTERNOON","EVENING","NIGHT","AS_NEEDED"].includes(slot)))) return error(400,"Invalid schedule")
      if (input.symptoms && (!Array.isArray(input.symptoms) || input.symptoms.some((s:string)=>!symptoms.includes(s)))) return error(400,"Invalid symptom")
      if (req.method==="POST") {
        if (!["name","form","unit","dose_amount","slots"].every(k=>input[k]) || !Array.isArray(input.slots) || !input.slots.length) return error(400,"Missing prescribed details")
        input.family_id=family
        input.patient_id=patient
        query.delete("family_id")
        query.delete("patient_id")
        query.delete("deleted_at")
        if(path==="medicines/custom") input.product_snapshot={source:"Manual"}
      } else {
        const id=path.slice("medication-records/".length)
        if(!uuid.test(id)) return error(400,"Invalid record ID")
        query.set("id","eq."+id)
      }
      body=JSON.stringify(input)
    } else return error(404,"Unknown endpoint")
    // Always use the caller token. The database enforces active family membership and patient scope.
    const upstream=await fetch(base+"/rest/v1/medicines?"+query,{method:req.method,headers,body})
    return upstream.ok ? reply(await upstream.json()) : error(upstream.status,"Record request failed")
  } catch (e) {
    return e instanceof RangeError || e instanceof SyntaxError ? error(400,"Invalid input") : error(503,"Service unavailable")
  }
})

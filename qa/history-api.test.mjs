import test from "node:test"
import assert from "node:assert/strict"

let handler
globalThis.Deno={serve:fn=>{handler=fn},env:{get:key=>key==="SUPABASE_URL"?"https://example.invalid":"test"}}
await import("../supabase/functions/api/index.ts")
const family="00000000-0000-0000-0000-000000000001"
const patient="00000000-0000-0000-0000-000000000002"
const scope="workspaceId="+family+"&familyMemberId="+patient
const headers={authorization:"Bearer synthetic"}
const url="https://example.invalid/functions/v1/api/"
let dbCalls=[]
globalThis.fetch=async (input,options)=>{
  const target=new URL(input)
  assert.equal(options.headers.Authorization,headers.authorization)
  if (target.pathname==="/auth/v1/user") return Response.json({id:"test"})
  dbCalls.push({target,options})
  return Response.json([])
}
test("history requires sign-in and explicit workspace and member",async()=>{
  const path=url+"medication-history/search"
  assert.equal((await handler(new Request(path))).status,401)
  assert.equal((await handler(new Request(path,{headers}))).status,400)
  assert.equal(dbCalls.length,0)
})
test("history preserves member scope, symptoms, dates and source filter",async()=>{
  const path=url+"medication-history/search?"+scope+"&symptom=heartburn&from=2026-01-01&prescriptionStatus=Prescribed"
  assert.equal((await handler(new Request(path,{headers}))).status,200)
  const p=dbCalls.pop().target.searchParams
  assert.equal(p.get("family_id"),"eq."+family)
  assert.equal(p.get("patient_id"),"eq."+patient)
  assert.equal(p.get("symptoms"),"cs.{Acidity}")
  assert.equal(p.get("start_date"),"gte.2026-01-01")
  assert.equal(p.get("prescription_status"),"eq.Prescribed")
})
test("body cannot override the patient or set a negative dose",async()=>{
  for(const body of [{patient_id:family},{dose_amount:-1},{slots:[]}]) {
    const request=new Request(url+"medication-records/"+patient+"?"+scope,{headers,method:"PATCH",body:JSON.stringify(body)})
    assert.equal((await handler(request)).status,400)
  }
  assert.equal(dbCalls.length,0)
})

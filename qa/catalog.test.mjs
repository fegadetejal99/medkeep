import test from "node:test"
import assert from "node:assert/strict"
import { search, ndc, byId, rxProduct } from "../supabase/functions/api/catalog.mjs"
test("preserve combination product and liquid strength",()=>{
  const row=ndc({product_ndc:"123",generic_name:"Alpha",active_ingredients:[{name:"A",strength:"2 mg/5 mL"},{name:"B",strength:"1 mg/5 mL"}]})
  assert.equal(row.ingredients.length,2)
  assert.equal(row.strength,"2 mg/5 mL + 1 mg/5 mL")
  assert.equal(row.form,undefined)
})
test("alias, exact ranking, pagination, cache and distinct variants",async()=>{
  let calls=0
  const provider=async q=>{
    calls++
    assert.equal(q,"acetaminophen")
    return Array.from({length:8},(_,i)=>({id:String(i),name:i===7?q:q+" "+i}))
  }
  const first=await search("Paracetamol",0,[provider])
  assert.equal(first.results[0].id,"7")
  assert.equal((await byId("7")).name,"acetaminophen")
  assert.equal((await search(" paracetamol ",1,[provider])).results.length,2)
  assert.equal(calls,1)
})
test("provider outage and validation",async()=>{
  const down=async()=>{throw new Error("429")}
  await assert.rejects(search("xx",0,[down]),RangeError)
  await assert.rejects(search("example",0,[down]))
  assert.equal((await search("example",0,[down,async()=>[{name:"Example",id:"1"}]])).total,1)
})
test("structured RxNorm strengths and missing denominator",()=>{
  const data={rxcuiStatusHistory:{metaData:{isCurrent:"YES"},attributes:{rxcui:"1",name:"Example"},
    definitionalFeatures:{ingredientAndStrength:[{baseName:"A",numeratorValue:"10",numeratorUnit:"mg",denominatorValue:"5",denominatorUnit:"mL"},{baseName:"B"}],doseFormConcept:[{doseFormName:"Oral solution"}]}}}
  const r=rxProduct(data)
  assert.equal(r.form,"Oral solution")
  assert.equal(r.ingredients[0].strength,"10 mg / 5 mL")
  assert.equal(r.ingredients[1].strength,undefined)
  assert.equal(r.doseAmount,undefined)
  assert.equal(rxProduct({}),undefined)
})

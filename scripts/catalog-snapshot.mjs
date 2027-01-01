import {writeFile} from "node:fs/promises"
import {ndc} from "../supabase/functions/api/catalog.mjs"
const rows=new Map()
for(const term of ["acetaminophen","metformin","ibuprofen","amoxicillin","cetirizine","cholecalciferol","vitamin D","omeprazole","albuterol","hydrocortisone","insulin","loratadine","aspirin","azithromycin","clotrimazole"]) {
  const query=encodeURIComponent('generic_name:"'+term+'" OR brand_name:"'+term+'"')
  const response=await fetch("https://api.fda.gov/drug/ndc.json?limit=100&search="+query,{signal:AbortSignal.timeout(12000)})
  if(!response.ok) { console.warn(term,response.status); continue }
  const data=await response.json()
  const variants=new Set()
  for(const item of data.results) {
    if(!item.product_ndc || !item.dosage_form || !item.active_ingredients?.length || item.marketing_end_date || !item.finished || !item.product_type?.startsWith("HUMAN")) continue
    const product=ndc(item)
    if(!product.name || !product.strength || product.ingredients.length>5) continue
    const key=JSON.stringify([product.name,product.form,product.route,product.ingredients])
    if(variants.has(key)) continue
    variants.add(key)
    rows.set(product.id,{...product,syncedAt:new Date().toISOString()})
  }
  console.log(term,variants.size)
}
if(rows.size<100) throw Error("Incomplete catalog")
await writeFile(new URL("../app/src/main/assets/catalog.json",import.meta.url),JSON.stringify([...rows.values()],null,2)+"\n")

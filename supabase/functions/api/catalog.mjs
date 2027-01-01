export const normalize = s => s.toLowerCase().replace(/[^\p{L}\p{N}]+/gu," ").trim()
const rx = "https://rxnav.nlm.nih.gov/REST/"
const fda = "https://api.fda.gov/drug/ndc.json"
// Additional licensed providers can implement this interface. Never load an
// unverified dataset or combine results by brand name alone.
/** @typedef {(q:string)=>Promise<Array<{id:string,name:string,source:string,externalId:string}>>} MedicineProvider */
const cache = new Map()
const products = new Map()
function store(map,key,value) {
  if (map.size >= 500) map.delete(map.keys().next().value)
  map.set(key,{value,until:Date.now()+3600000})
}
function get(map,key) {
  const entry = map.get(key)
  if (entry && entry.until > Date.now()) return entry.value
}
const limits = new Map()
async function request(url) {
  const source=url.startsWith(rx) ? "rx" : "fda"
  const now=Date.now()
  const recent=(limits.get(source)||[]).filter(t=>now-t < (source==="rx"?1000:60000))
  if (recent.length >= (source==="rx"?18:35)) throw new Error("Provider busy")
  limits.set(source,[...recent,now])
  const res = await fetch(url,{signal:AbortSignal.timeout(3500)})
  if (res.status === 404) return {}
  if (!res.ok) throw new Error("Provider unavailable")
  return res.json()
}
export function ndc(r) {
  const ingredients = r.active_ingredients || []
  return {id:"ndc-"+r.product_ndc,source:"openFDA",externalId:r.product_ndc,
    name:r.brand_name || r.generic_name,generic:r.generic_name,aliases:[r.generic_name,r.brand_name].filter(Boolean),
    ingredients,strength:ingredients.map(i=>i.strength).filter(Boolean).join(" + "),
    form:r.dosage_form,route:r.route?.join(", "),manufacturer:r.labeler_name,
    sourceUrl:fda+"?search=product_ndc:"+encodeURIComponent(r.product_ndc)}
}
async function openFDA(q) {
  const tokens=q.split(" ").filter(w=>!/^\d/.test(w))
  if (!tokens.length) return []
  const term=tokens.map(w=>"(brand_name:"+w+"* OR generic_name:"+w+"*)").join(" AND ")
  const data=await request(fda+"?limit=60&search="+encodeURIComponent(term))
  return (data.results||[]).filter(r=>r.product_ndc).map(ndc)
}
async function rxNorm(q) {
  const data=await request(rx+"drugs.json?name="+encodeURIComponent(q))
  const found=(data.drugGroup?.conceptGroup||[]).flatMap(g=>g.conceptProperties||[])
  if (!found.length) {
    const fuzzy=await request(rx+"approximateTerm.json?maxEntries=8&option=1&term="+encodeURIComponent(q))
    found.push(...(fuzzy.approximateGroup?.candidate||[]))
  }
  return found.filter(r=>r.rxcui && r.name).map(r=>({id:"rx-"+r.rxcui,source:"RxNorm",
    externalId:r.rxcui,name:r.name,aliases:[r.synonym].filter(Boolean),ingredients:[],
    sourceUrl:rx+"rxcui/"+r.rxcui+"/properties.json"}))
}
export function rxProduct(data) {
  const {metaData,attributes,definitionalFeatures:features={}}=data.rxcuiStatusHistory || {}
  if (metaData?.isCurrent!=="YES" || !attributes?.rxcui || !attributes.name) return
  const ingredients=(features.ingredientAndStrength||[]).map(i=>{
    const complete=i.numeratorValue && i.numeratorUnit && i.denominatorValue && i.denominatorUnit
    return {
      name:i.activeIngredientName || i.baseName, baseName:i.baseName,
      strength:complete ? i.numeratorValue+" "+i.numeratorUnit+" / "+i.denominatorValue+" "+i.denominatorUnit : undefined,
      amount:i.numeratorValue,unit:i.numeratorUnit,perAmount:i.denominatorValue,perUnit:i.denominatorUnit
    }
  })
  const forms=features.doseFormConcept||[]
  return {id:"rx-"+attributes.rxcui,externalId:attributes.rxcui,source:"RxNorm",name:attributes.name,
    aliases:ingredients.map(i=>i.baseName).filter(Boolean), ingredients,
    generic:attributes.isBranded==="NO" ? attributes.name : undefined,
    strength:ingredients.map(i=>i.strength).filter(Boolean).join(" + "),
    form:forms.length===1 ? forms[0].doseFormName : undefined,
    sourceUrl:rx+"rxcui/"+attributes.rxcui+"/historystatus.json"}
}

export async function byId(id) {
  const cached=get(products,id)
  if (cached && !cached.partial) return cached
  let product
  if (/^rx-\d+$/.test(id)) {
    product=rxProduct(await request(rx+"rxcui/"+id.slice(3)+"/historystatus.json"))
  } else if (/^ndc-\d+-\d+$/.test(id)) {
    const code=id.slice(4)
    const response=await request(fda+"?search=product_ndc:"+encodeURIComponent('"'+code+'"'))
    const item=response.results?.find(r=>r.product_ndc===code)
    if(item) product=ndc(item)
  }
  if(!product) return
  const entry={...product,syncedAt:new Date().toISOString()}
  store(products,id,entry)
  return entry
}
export async function search(raw,page=0,providers=[rxNorm,openFDA]) {
  const q=normalize(raw)
  if(q.length<3 || q.length>100 || !Number.isInteger(page) || page<0 || page>200) throw new RangeError()
  let rows=get(cache,q)
  if (!rows) {
    const alias=q.replace(/\bparacetamol\b/g,"acetaminophen")
    const replies=await Promise.allSettled(providers.map(p=>p(alias)))
    if (replies.every(r=>r.status==="rejected")) throw new Error("Unavailable")
    const unique=new Map()
    for (const res of replies) for (const r of res.value||[]) {
      if (!r.name || !r.id || unique.has(r.id)) continue
      const entry={...r,syncedAt:new Date().toISOString()}
      unique.set(r.id,entry)
    }
    const score=r=>{
      const name=normalize(r.name)
      const full=normalize([name,r.generic,r.strength,r.form].join(" "))
      return name===alias ? 0 : alias.split(" ").every(t=>full.includes(t)) ? 1 : name.startsWith(alias) ? 2 : 3
    }
    rows=[...unique.values()].sort((a,b)=>score(a)-score(b))
    if (replies.every(r=>r.status==="fulfilled")) store(cache,q,rows)
  }
  const results=await Promise.all(rows.slice(page*6,page*6+6).map(async row=>{
    if(row.source!=="RxNorm") return row
    const details=await byId(row.id).catch(()=>undefined)
    if(!details) return {...row,partial:true}
    return {...details,aliases:[...new Set([...details.aliases,...row.aliases])]}
  }))
  for (const r of results) store(products,r.id,r)
  return {results,total:rows.length}
}

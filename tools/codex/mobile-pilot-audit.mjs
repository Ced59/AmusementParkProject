#!/usr/bin/env node
// IMP-002 — public catalogue audit. Node >= 18, no dependencies or credentials.
// All production requests are serial, bounded and read-only; no media downloads.
import { mkdir, writeFile } from "node:fs/promises";
import { resolve, join } from "node:path";
import { createHash } from "node:crypto";
import { gzipSync } from "node:zlib";
import assert from "node:assert/strict";

const BASE="https://amusement-parks.fun/api/";
const PARKS=[
  ["le-fleury","Le Fleury","4e0155db-9dbf-4755-a32f-0cc8950d61c4"],
  ["bellewaerde","Bellewaerde","c31436aa-3df2-42c1-b983-01d820ba1fa1"],
  ["bagatelle","Parc Bagatelle","34fe89e3-3d5f-44db-9b98-8106e065929a"],
  ["recre-des-3-cures","La Récré des 3 Curés","9cebd5ae-dc2c-4c8c-a6a4-d2a2dda33d1c"],
];
const LOCALES=["fr","en","de","nl","it","es","pl","pt"];
const POINTS=["entrance","exit","fastPassEntrance","reducedMobilityEntrance"];
const MAX_BYTES=8*1024*1024, MAX_REQUESTS=60, MAX_PAGES=3, DELAY_MS=1200, TIMEOUT_MS=25000;
const sleep=ms=>new Promise(r=>setTimeout(r,ms)), utc=()=>new Date().toISOString();
const obj=x=>x!==null&&typeof x==="object"&&!Array.isArray(x);
const arr=x=>Array.isArray(x)?x:[];
const nonempty=x=>typeof x==="string"&&x.trim().length>0;
const intOrNull=x=>Number.isSafeInteger(x)&&x>=0?x:null;
const norm=x=>typeof x==="string"?x.toLowerCase():"";
const det=x=>x.attractionDetails??{};
function validPoint(x){
  return obj(x)&&Number.isFinite(x.latitude)&&Number.isFinite(x.longitude)
    &&Math.abs(x.latitude)<=90&&Math.abs(x.longitude)<=180&&(x.latitude!==0||x.longitude!==0);
}
function visibleCurrent(x){return x.isVisible===true&&!["closeddefinitively","relocated"].includes(norm(det(x).status));}
function tally(xs,fn){const d=Object.create(null);for(const x of xs){const k=String(fn(x)??"Unknown");d[k]=(d[k]??0)+1;}return d;}
function languages(x){return new Set(arr(x.descriptions).filter(d=>nonempty(d?.value)).map(d=>norm(d.languageCode)));}
function coverage(xs){
  return {items:xs.length,byCategory:tally(xs,x=>x.category),marker:xs.filter(validPoint).length,
    // The public list Mongo projection omits AttractionLocations even when stored.
    markerOrFunctional:null,
    withoutMainMarker:xs.filter(x=>!validPoint(x)).map(x=>({id:x.id,name:x.name,category:x.category,type:x.type})),
    zoneAssigned:xs.filter(x=>nonempty(x.zoneId)).length,
    descriptionsByLocale:Object.fromEntries(LOCALES.map(l=>[l,xs.filter(x=>languages(x).has(l)).length]))};
}
function projectLocale(value,locale){
  if(Array.isArray(value)){
    if(value.length&&value.every(x=>obj(x)&&"languageCode"in x&&"value"in x))return value.filter(x=>norm(x.languageCode)===locale);
    return value.map(x=>projectLocale(x,locale));
  }
  if(obj(value))return Object.fromEntries(Object.entries(value).map(([k,v])=>[k,projectLocale(v,locale)]));
  return value;
}
function projectedBytes(park,zones,items,locale){
  // Diagnostic projection only: no media, tiles or database overhead.
  const row=x=>Object.fromEntries(["id","name","names","slug","category","type","subtype","zoneId","sortOrder","latitude","longitude","descriptions","attractionDetails","attractionLocations"].filter(k=>k in x).map(k=>[k,x[k]]));
  const p=Object.fromEntries(["id","name","countryCode","type","status","latitude","longitude","descriptions","city","street","websiteUrl"].filter(k=>k in park).map(k=>[k,park[k]]));
  const raw=Buffer.from(JSON.stringify(projectLocale({park:p,zones:zones.filter(obj).map(row),items:items.map(row)},locale)),"utf8");
  return {jsonBytes:raw.length,gzipBytes:gzipSync(raw).length};
}
function summarize(park,map,itemPage,zonePage){
  if(!obj(park)||!Array.isArray(itemPage?.data))return {state:"incomplete",reason:"Missing detail or item list"};
  const all=itemPage.data.filter(obj),items=all.filter(visibleCurrent),rides=items.filter(x=>norm(x.category)==="attraction");
  const conditions=rides.flatMap(x=>arr(det(x).accessConditions)).filter(obj);
  const knownZoneIds=new Set(arr(zonePage?.data).filter(obj).map(z=>z.id).filter(nonempty));
  const itemIds=new Set(items.map(x=>x.id).filter(nonempty));
  const mapShape=obj(map)&&Array.isArray(map.items)&&Array.isArray(map.unlocatedItems);
  const mapLocated=mapShape?map.items.filter(obj):[],mapUnlocated=mapShape?map.unlocatedItems.filter(obj):[];
  const mapIds=new Set([...mapLocated,...mapUnlocated].map(x=>x.id).filter(nonempty));
  const duplicateIds=Object.entries(tally(items,x=>x.id)).filter(([k,v])=>v>1).map(([k])=>k);
  const unknownVisibility=all.filter(x=>typeof x.isVisible!=="boolean").length;
  const missingIds=items.filter(x=>!nonempty(x.id)).length;
  return {state:itemPage.complete&&zonePage?.complete&&mapShape&&!unknownVisibility&&!missingIds&&!duplicateIds.length?"measured":"partial",
    returnedItems:all.length,excluded:all.length-items.length,unknownVisibility,missingIds,duplicateIds,...coverage(items),
    functionalPointCoverage:{state:"unavailable",reason:"Public list projection omits AttractionLocations; map projection has no functional points. Obtain current authorized Park Graph evidence or a bounded contract returning the field."},
    rides:{...coverage(rides),entrances:Object.fromEntries(POINTS.map(k=>[k,null])),
      conditionsPresent:rides.filter(x=>arr(det(x).accessConditions).length>0).length,conditionCount:conditions.length,
      conditionsWithSource:conditions.filter(x=>nonempty(x.sourceUrl)||nonempty(x.sourceReference)).length,
      conditionsWithVerifiedAt:conditions.filter(x=>nonempty(x.verifiedAtUtc)).length,
      conditionsWithSchemaV1:conditions.filter(x=>x.provenanceSchemaVersion===1).length,
      accessibilityKnown:rides.filter(x=>typeof det(x).isAccessibleForReducedMobility==="boolean").length,
      indoorKnown:rides.filter(x=>typeof det(x).isIndoor==="boolean").length,statuses:tally(rides,x=>det(x).status)},
    services:items.filter(x=>norm(x.category)==="service").map(x=>({id:x.id,name:x.name,type:x.type,hasMainMarker:validPoint(x)})),
    zones:zonePage?.complete?knownZoneIds.size:null,
    unknownZoneReferences:zonePage?.complete?items.filter(x=>nonempty(x.zoneId)&&!knownZoneIds.has(x.zoneId)).map(x=>({id:x.id,name:x.name,zoneId:x.zoneId})):null,
    map:mapShape?{located:mapLocated.length,unlocated:mapUnlocated.length,validCoordinates:mapLocated.filter(validPoint).length,
      missingFromMap:[...itemIds].filter(id=>!mapIds.has(id)),onlyInMap:[...mapIds].filter(id=>!itemIds.has(id)),
      officialMaps:arr(map.officialMaps).filter(obj).map(m=>({id:m.id,year:m.year,format:m.format,languageCode:m.languageCode,sizeInBytes:m.sizeInBytes,lastVerifiedAtUtc:m.lastVerifiedAtUtc,sourcePageUrl:m.sourcePageUrl})),
      officialMapsFieldPresent:Array.isArray(map.officialMaps)}:null,
    textProjectionByLocale:Object.fromEntries(LOCALES.map(l=>[l,projectedBytes(park,arr(zonePage?.data),items,l)])),
    caveat:"Measured refers only to the list/map/zone scope. Functional point coverage is unavailable, not zero. Numerical validity is not positional accuracy; provenance fields are not proof of rights; no pack generated."};
}
class AuditStop extends Error{}
let count=0,last=0,rawDir=null;
const requests=[];
async function get(path,key){
  if(count>=MAX_REQUESTS)throw new AuditStop("Request budget reached");
  if(path.startsWith("/")||path.includes("..")||path.includes("://"))throw new AuditStop("Invalid relative path");
  const url=new URL(path,BASE);
  if(!url.href.startsWith(BASE))throw new AuditStop("Unexpected origin");
  await sleep(Math.max(0,DELAY_MS-(Date.now()-last)));last=Date.now();count++;
  const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),TIMEOUT_MS);
  const entry={key,url:url.href,atUtc:utc(),status:null,bytes:null,sha256:null,error:null};requests.push(entry);
  try{
    const res=await fetch(url,{method:"GET",headers:{Accept:"application/json","User-Agent":"AmusementParksFun-IMP002-Audit/1.0"},redirect:"error",signal:controller.signal});
    entry.status=res.status;entry.retryAfter=res.headers.get("retry-after");
    if(res.status===429||res.status>=500){await res.body?.cancel();throw new AuditStop("HTTP "+res.status+"; stopped; Retry-After="+(entry.retryAfter??"unspecified"));}
    if(!res.ok){
      await res.body?.cancel();entry.error="HTTP "+res.status;
      if([401,403].includes(res.status))throw new AuditStop("Public access refused; no bypass attempted");
      return null;
    }
    if(!(res.headers.get("content-type")??"").toLowerCase().includes("json")){await res.body?.cancel();throw new AuditStop("Unexpected non-JSON response");}
    if(!res.body)throw new AuditStop("Empty response");
    const reader=res.body.getReader(),chunks=[];let bytes=0;
    for(;;){const {value,done}=await reader.read();if(done)break;bytes+=value.length;
      if(bytes>MAX_BYTES){await reader.cancel();throw new AuditStop("Response exceeded 8 MiB limit");}chunks.push(Buffer.from(value));}
    const body=Buffer.concat(chunks);entry.bytes=body.length;entry.sha256=createHash("sha256").update(body).digest("hex");
    const result=JSON.parse(body.toString("utf8"));
    if(rawDir)await writeFile(join(rawDir,key+".json"),body,{flag:"wx"});
    return result;
  }catch(e){entry.error=String(e.message??e);throw e instanceof AuditStop?e:new AuditStop(entry.error);}
  finally{clearTimeout(timer);}
}
async function paged(path,key){
  const data=[];let total=null,pages=null,complete=false;
  for(let page=1;page<=MAX_PAGES;page++){
    const r=await get(path+(path.includes("?")?"&":"?")+"page="+page+"&size=100",key+"-p"+page);
    if(!obj(r)||!Array.isArray(r.data)||!obj(r.pagination))break;
    const t=intOrNull(r.pagination.totalItems),p=intOrNull(r.pagination.totalPages),actual=intOrNull(r.pagination.currentPage);
    if(actual!==null&&actual!==page)break;
    if(page===1){total=t;pages=p;}else if(total!==t||pages!==p)break;
    data.push(...r.data);
    if(total!==null&&pages!==null&&page>=pages){complete=data.length===total;break;}
    if(total===null||pages===null||!r.data.length)break;
  }return {data,total,pages,complete};
}
function mediaMeta(r){return obj(r)&&Array.isArray(r.data)?{total:intOrNull(r.pagination?.totalItems),sampleCount:r.data.length}:null;}
async function auditPark([slug,name,id]){
  const detail=await get("parks/"+id+"/detail-summary",slug+"-summary");
  if(!obj(detail)||!obj(detail.park)||detail.park.id!==id||detail.park.isVisible!==true)return {slug,name,id,state:"incomplete",reason:"Public park detail not confirmed"};
  const map=await get("parks/"+id+"/map-items",slug+"-map");
  const items=await paged("park-items/park/"+id+"?includeHidden=false",slug+"-items");
  const zones=await paged("park-zones/park/"+id,slug+"-zones");
  const now=new Date(),until=new Date(now.getTime()+30*86400000);
  const hours=await get("parks/"+id+"/opening-hours?from="+now.toISOString().slice(0,10)+"&to="+until.toISOString().slice(0,10),slug+"-hours");
  const pricing=await get("parks/"+id+"/pricing",slug+"-pricing");
  const images=await get("images/parks/"+id+"/park-items?page=1&size=1",slug+"-image-count");
  const videos=await get("videos/parks/"+id+"/park-items?page=1&size=1",slug+"-video-count");
  return {slug,name,id,source:"anonymous public HTTP GET",stats:detail.stats??null,hasCurrentPricing:detail.hasCurrentPricing??null,
    park:{status:detail.park.status,latitude:detail.park.latitude,longitude:detail.park.longitude,visible:detail.park.isVisible},
    list:{reportedTotal:items.total,pages:items.pages,complete:items.complete},zoneList:{reportedTotal:zones.total,complete:zones.complete},
    ...summarize(detail.park,map,items,zones),
    hours:obj(hours)?{timeZoneId:hours.timeZoneId,sourceUrl:hours.sourceUrl,lastVerifiedAtUtc:hours.lastVerifiedAtUtc,firstDate:hours.firstDate,lastDate:hours.lastDate,daysReturned:Array.isArray(hours.days)?hours.days.length:null}:null,
    pricing:obj(pricing)?{currencyCode:pricing.currencyCode,sourceUrl:pricing.sourceUrl,lastVerifiedAtUtc:pricing.lastVerifiedAtUtc,admissionOffers:Array.isArray(pricing.admissionOffers)?pricing.admissionOffers.length:null}:null,
    images:mediaMeta(images),videos:mediaMeta(videos)};
}
function selfTest(){
  const park={id:"p",name:"Fixture",descriptions:[{languageCode:"fr",value:"test"},{languageCode:"en",value:"test"}]};
  const entries=[
    {id:"a",name:"A",category:"Attraction",isVisible:true,latitude:50,longitude:3,attractionDetails:{status:"Operating",isAccessibleForReducedMobility:false,accessConditions:[{sourceUrl:"https://example.invalid",provenanceSchemaVersion:1}]},attractionLocations:{entrance:{latitude:50,longitude:3}},descriptions:[{languageCode:"fr",value:"a"}]},
    {id:"b",name:"B",category:"Attraction",isVisible:true,latitude:0,longitude:0,attractionDetails:{status:"Operating"},attractionLocations:{exit:{latitude:50,longitude:3}}},
    {id:"c",name:"C",category:"Attraction",isVisible:true,latitude:50,longitude:3,attractionDetails:{status:"ClosedDefinitively"}},
    {id:"d",name:"D",category:"Service",isVisible:false,latitude:50,longitude:3},
    {id:"e",name:"E",category:"Service",isVisible:true,latitude:null,longitude:null},
    {id:"f",name:"F",category:"Attraction",isVisible:true,attractionDetails:{status:"Relocated"}},
  ];
  const map={items:[{id:"a",latitude:50,longitude:3}],unlocatedItems:[{id:"b"},{id:"e"}],officialMaps:[]};
  const r=summarize(park,map,{data:entries,complete:true},{data:[],complete:true});
  assert.equal(validPoint({latitude:0,longitude:0}),false);
  assert.equal(validPoint({latitude:91,longitude:3}),false);
  assert.equal(validPoint({latitude:null,longitude:3}),false);
  assert.equal(r.functionalPointCoverage.state,"unavailable");
  assert.equal(r.items,3);assert.equal(r.rides.items,2);assert.equal(r.rides.markerOrFunctional,null);
  assert.equal(r.rides.entrances.entrance,null);assert.equal(r.rides.entrances.exit,null);
  assert.equal(r.rides.accessibilityKnown,1);assert.equal(r.rides.conditionsWithSource,1);
  assert.equal(r.withoutMainMarker.length,2);assert.equal(r.descriptionsByLocale.fr,1);assert.equal(r.state,"measured");
  assert.equal(summarize(park,map,{data:entries,complete:false},{data:[],complete:true}).state,"partial");
  assert.equal(summarize(park,null,{data:entries,complete:true},{data:[],complete:true}).state,"partial");
  assert.equal(projectLocale(park,"fr").descriptions.length,1);
  const projected=entries.map(({attractionLocations,...item})=>item);
  const rProjected=summarize(park,map,{data:projected,complete:true},{data:[],complete:true});
  assert.equal(rProjected.markerOrFunctional,null);
  assert.equal(rProjected.rides.entrances.reducedMobilityEntrance,null);
  assert.equal(rProjected.withoutMainMarker.length,r.withoutMainMarker.length);
  assert.equal(rProjected.functionalPointCoverage.state,"unavailable");
  console.log("21 assertions passed (synthetic fixtures; no network).");
}
async function main(){
  const args=process.argv.slice(2);
  if(args.includes("--self-test")){selfTest();return;}
  if(args.includes("--help")){console.log("node mobile-pilot-audit.mjs [--alternatives] [--save-raw] [--out NEW_DIRECTORY] | --self-test");return;}
  const idx=args.indexOf("--out");if(idx>=0&&!args[idx+1])throw new Error("--out requires a new directory");
  const out=resolve(idx>=0?args[idx+1]:"imp002-audit-"+utc().replace(/[:.]/g,"-"));
  await mkdir(out,{recursive:false});
  if(args.includes("--save-raw")){rawDir=join(out,"raw");await mkdir(rawDir);}
  const report={schemaVersion:2,startedAtUtc:utc(),sourceBase:BASE,requestLimit:MAX_REQUESTS,responseLimitBytes:MAX_BYTES,delayMs:DELAY_MS,parks:[],requests,capabilities:null,stopped:null};
  try{
    report.capabilities=await get("public/capabilities","capabilities");
    for(const park of PARKS.slice(0,args.includes("--alternatives")?4:2)){console.log("Audit "+park[1]);report.parks.push(await auditPark(park));}
  }catch(e){report.stopped=String(e.message??e);console.error("Audit stopped: "+report.stopped);process.exitCode=2;}
  finally{
    report.endedAtUtc=utc();report.completenessScope="public list, map and zones only; excludes functional points, media rights and pilot readiness";report.complete=!report.stopped&&report.parks.length===(args.includes("--alternatives")?4:2)&&report.parks.every(p=>p.state==="measured");
    await writeFile(join(out,"summary.json"),JSON.stringify(report,null,2)+"\n",{flag:"wx"});
    console.log("Report: "+join(out,"summary.json")+"; requests="+count+"; complete="+report.complete);
    if(!report.complete)process.exitCode=2;
  }
}
main().catch(e=>{console.error(String(e.message??e));process.exitCode=2;});

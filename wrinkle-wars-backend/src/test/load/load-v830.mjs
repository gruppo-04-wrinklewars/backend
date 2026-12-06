// Run only inside the isolated Docker network created by test-load-v8.3.0.ps1.
import {randomUUID} from 'node:crypto';
import assert from 'node:assert/strict';
const base='http://backend:8080';
const delay=ms=>new Promise(r=>setTimeout(r,ms));
// The HTTP server starts before CommandLineRunner seeds finish. Maintenance alone
// is not readiness: the FAQ seed is committed atomically by the final runner (@Order(40)).
// These exact seed counts apply only to this fresh, disposable database.
const readyDeadline=Date.now()+300000;
let ready=false,lastReadiness='no response',attempt=0;
async function probe(path){
 const r=await fetch(base+path,{signal:AbortSignal.timeout(3000)});
 if(!r.ok)throw new Error(`${path}: HTTP ${r.status}`);
 return r.json();
}
while(Date.now()<readyDeadline){
 attempt++;
 try{
  const publications=await probe('/api/public/publications');
  const faqs=Array.isArray(publications)?publications.filter(p=>p.kind==='faq').length:0;
  if(faqs!==228)throw new Error(`Seeded FAQs: ${faqs}/228`);
  const [cards,packs,maintenance]=await Promise.all([probe('/api/cards'),probe('/api/packs'),probe('/api/public/maintenance')]);
  if(!Array.isArray(cards)||cards.length!==80)throw new Error(`Incomplete catalog: ${cards?.length??0}/80`);
  if(!Array.isArray(packs)||!['MEMORIES','MEDALS','RELICS'].every(code=>packs.some(p=>p.code===code&&p.enabled===true)))throw new Error('Base packs are not available yet');
  if(maintenance?.active!==false)throw new Error('Maintenance active or invalid state');
  ready=true;console.log('READY: 228 FAQs, 80 cards, 3 active Base packs. Starting measurements.');break;
 }catch(e){lastReadiness=String(e.message||e);if(attempt===1||attempt%10===0)console.log(`WAIT READY: ${lastReadiness}`);}
 await delay(1000);
}
if(!ready)throw new Error(`Test backend not ready within 300 seconds: ${lastReadiness}`);
function client(metrics){
 const jar=new Map();let csrf='';
 async function request(path,method='GET',body){
  const start=performance.now();try{
   const headers={};if(jar.size)headers.Cookie=[...jar].map(([k,v])=>`${k}=${v}`).join('; ');
   if(method!=='GET'){headers['Content-Type']='application/json';headers['X-CSRF-TOKEN']=csrf;}
   const r=await fetch(base+path,{method,headers,body:body===undefined?undefined:JSON.stringify(body),signal:AbortSignal.timeout(15000)});
   for(const c of r.headers.getSetCookie()){const first=c.split(';',1)[0],idx=first.indexOf('=');if(idx>0){const k=first.slice(0,idx),v=first.slice(idx+1);if(v)jar.set(k,v);else jar.delete(k);}}
   const text=await r.text();if(!r.ok){
    let detail='';try{const problem=JSON.parse(text);detail=String(problem.detail||problem.message||problem.error||'').replace(/[\r\n]+/g,' ').slice(0,250)}catch{}
    throw new Error(`${method} ${path}: HTTP ${r.status}${detail?' - '+detail:''}`);
   }
   const value=text?JSON.parse(text):null;metrics.push({ms:performance.now()-start,ok:true});return value;
  }catch(e){metrics.push({ms:performance.now()-start,ok:false});throw e}
 }
 return {request,refreshCsrf:async()=>{csrf=(await request('/api/auth/csrf')).token;}};
}
async function worker(stage,workerId,metrics){
 const {request,refreshCsrf}=client(metrics);
 await refreshCsrf();
 const key=`load_${stage}_${workerId}_${randomUUID().replaceAll('-','').slice(0,14)}`;
 await request('/api/auth/register','POST',{email:`${key}@example.org`,displayName:key,name:'Load',surname:'Fixture',password:`Test${randomUUID()}A1`});
 await refreshCsrf();
 const packs=await request('/api/inventory/packs');assert.ok(packs.length>=3);
 const cards=await request(`/api/inventory/packs/${packs[0].id}/open`,'POST');assert.equal(cards.length,5);
 for(let i=0;i<3;i++){await request('/api/cards');await request('/api/packs');await request('/api/collection');await request('/api/public/maintenance');}
 await request('/api/auth/logout','POST');
}
let totalErrors=0,totalRequests=0,totalRequestErrors=0,totalFailedWorkers=0;
for(const concurrency of [2,5,10]){
 const metrics=[];const start=performance.now();const outcomes=await Promise.allSettled(Array.from({length:concurrency},(_,i)=>worker(concurrency,i,metrics)));
 const duration=(performance.now()-start)/1000, sorted=metrics.map(m=>m.ms).sort((a,b)=>a-b), errors=metrics.filter(m=>!m.ok).length,failedWorkers=outcomes.filter(x=>x.status==='rejected');
 // Count request errors and failed workers separately; never retry a mutation.
 totalErrors+=failedWorkers.length;
 if(errors>0&&failedWorkers.length===0)totalErrors+=errors;
 totalRequests+=metrics.length;totalRequestErrors+=errors;totalFailedWorkers+=failedWorkers.length;
 const percentile=p=>sorted.length?Math.round(sorted[Math.min(sorted.length-1,Math.ceil(p*sorted.length)-1)]):null;
 console.log(JSON.stringify({concurrency,requests:metrics.length,errors,failedWorkers:failedWorkers.length,seconds:+duration.toFixed(2),requestsPerSecond:+(metrics.length/duration).toFixed(2),p50Ms:percentile(.5),p95Ms:percentile(.95),maxMs:percentile(1)}));
 for(const x of failedWorkers)console.error(String(x.reason?.message||x.reason));
}
console.log(JSON.stringify({summary:true,requests:totalRequests,errors:totalRequestErrors,failedWorkers:totalFailedWorkers,expectedRequests:306}));
if(totalErrors||totalRequests!==306)process.exitCode=1;
// Separate smoke flow: two independent sessions, a complete proposal, privacy and recipient consent.
const smokeMetrics=[];
async function tradePlayer(label){
 const c=client(smokeMetrics);await c.refreshCsrf();
 const key=`trade_${label}_${randomUUID().replaceAll('-','').slice(0,14)}`;
 const player=await c.request('/api/auth/register','POST',{email:`${key}@example.org`,displayName:key,password:`Test${randomUUID()}A1`});
 await c.refreshCsrf();const packs=await c.request('/api/inventory/packs');assert.ok(packs.length>=3);
 const opened=await c.request(`/api/inventory/packs/${packs[0].id}/open`,'POST');assert.equal(opened.length,5);
 return {c,player};
}
try {
 const a=await tradePlayer('a'),b=await tradePlayer('b');
 const own=await a.c.request(`/api/users/${a.player.id}/tradable-cards`);
 const other=await a.c.request(`/api/users/${b.player.id}/tradable-cards`);
 assert.ok(own.length>0&&other.length>0);assert.ok(own[0].instanceId);assert.ok(other.every(row=>!Object.hasOwn(row,'instanceId')));
 const proposal=await a.c.request('/api/trades','POST',{recipientId:b.player.id,offeredCardId:own[0].instanceId,requestedCardId:other[0].cardId});
 assert.equal(proposal.status,'PENDING');assert.equal(proposal.requestedCardId,other[0].cardId);
 const incoming=await b.c.request(`/api/trades/${proposal.id}`);assert.equal(incoming.offeredCardId,null);
 const accepted=await b.c.request(`/api/trades/${proposal.id}/accept`,'POST');assert.equal(accepted.status,'ACCEPTED');assert.equal(accepted.counterOfferedModelId,null);
 const history=await a.c.request(`/api/trades/${proposal.id}`);assert.equal(history.status,'ACCEPTED');assert.equal(history.offeredCardId,null);
 await a.c.request('/api/auth/logout','POST');await b.c.request('/api/auth/logout','POST');
 assert.equal(smokeMetrics.length,18);console.log(JSON.stringify({directTradeSmoke:true,requests:smokeMetrics.length,errors:0,expectedRequests:18}));
} catch(e) {console.error('DIRECT TRADE SMOKE FAILED: '+String(e.message||e));console.log(JSON.stringify({directTradeSmoke:false,requests:smokeMetrics.length,errors:smokeMetrics.filter(m=>!m.ok).length,expectedRequests:18}));process.exitCode=1;}

// Run only on a fresh isolated Compose project with synthetic accounts and a private Mailpit.
import {randomUUID} from 'node:crypto';
import {setTimeout as delay} from 'node:timers/promises';
const backend='http://backend:8080', mailpit='http://mailpit:8025';
function check(value,message){if(!value)throw new Error(message);}
function client(){
 const jar=new Map();let csrf='';
 async function request(path,method='GET',body){
  const headers={Accept:'application/json'};
  if(jar.size)headers.Cookie=[...jar].map(([k,v])=>`${k}=${v}`).join('; ');
  if(method!=='GET'){headers['Content-Type']='application/json';headers['X-CSRF-TOKEN']=csrf;}
  const r=await fetch(backend+path,{method,headers,body:body===undefined?undefined:JSON.stringify(body),signal:AbortSignal.timeout(15000),redirect:'manual'});
  for(const cookie of r.headers.getSetCookie()){const pair=cookie.split(';')[0];const i=pair.indexOf('=');if(i>0){const k=pair.slice(0,i),v=pair.slice(i+1);if(v)jar.set(k,v);else jar.delete(k);}}
  const text=await r.text();let data=null;try{data=JSON.parse(text);}catch{}
  return {status:r.status,data};
 }
 return {request,refresh:async()=>{const r=await request('/api/auth/csrf');check(r.status===200&&r.data?.token,'CSRF unavailable');csrf=r.data.token;}};
}
async function inbox(path){const r=await fetch(mailpit+path,{signal:AbortSignal.timeout(5000)});check(r.ok,'Mailpit API unavailable');return r.json();}
async function main(){
 // The HTTP listener starts before seed runners complete. Match the existing load-test readiness gate.
 const deadline=Date.now()+300000;let ready=false,lastReadiness='no response',attempt=0;
 async function probe(path){
  const r=await fetch(backend+path,{signal:AbortSignal.timeout(3000)});
  check(r.ok,`${path}: HTTP ${r.status}`);return r.json();
 }
 while(Date.now()<deadline){
  attempt++;
  try{
   const publications=await probe('/api/public/publications');
   const faqs=Array.isArray(publications)?publications.filter(p=>p.kind==='faq').length:0;
   check(faqs===228,`Seeded FAQs: ${faqs}/228`);
   const [cards,packs,maintenance]=await Promise.all([probe('/api/cards'),probe('/api/packs'),probe('/api/public/maintenance')]);
   check(Array.isArray(cards)&&cards.length===80,`Incomplete catalog: ${cards?.length??0}/80`);
   check(Array.isArray(packs)&&['MEMORIES','MEDALS','RELICS'].every(code=>packs.some(p=>p.code===code&&p.enabled===true)),'Base packs not ready');
   check(maintenance?.active===false,'Maintenance active or invalid state');
   await inbox('/api/v1/messages');ready=true;
   console.log('READY: 228 FAQs, 80 cards, 3 active Base packs, Mailpit available.');break;
  }catch(e){lastReadiness=String(e.message||e);if(attempt===1||attempt%10===0)console.log(`WAIT READY: ${lastReadiness}`);}
  await delay(1000);
 }
 check(ready,`Isolated stack did not become ready: ${lastReadiness}`);
 const key='mailpit_'+randomUUID().replaceAll('-','').slice(0,20),email=key+'@example.org';
 const oldPassword='Before'+randomUUID()+'A1!', newPassword='After'+randomUUID()+'A1!';
 const original=client();await original.refresh();
 const registration=await original.request('/api/auth/register','POST',{email,displayName:key,name:'Mailpit',surname:'Fixture',password:oldPassword});
 check([200,201].includes(registration.status),`Registration failed: HTTP ${registration.status}`);
 console.log('REGISTER: synthetic account created.');
 check((await original.request('/api/auth/me')).status===200,'Initial session invalid');
 const recovery=client();await recovery.refresh();
 const unknown=await recovery.request('/api/auth/forgot-password','POST',{email:'unknown-'+key+'@example.org'});
 const known=await recovery.request('/api/auth/forgot-password','POST',{email});
 check(known.status===202&&unknown.status===202&&JSON.stringify(known.data)===JSON.stringify(unknown.data),'Recovery response differs');
 let found;
 for(let i=0;i<60;i++){
  const listing=await inbox('/api/v1/messages');
  found=(listing.messages??[]).find(m=>m.To?.some(t=>t.Address===email));
  if(found)break;await delay(1000);
 }
 check(found?.ID,'Recovery email not captured');
 const message=await inbox('/api/v1/message/'+encodeURIComponent(found.ID));
 check(message.Subject==='Wrinkle Wars - recupero password','Unexpected message subject');
 check(message.To?.some(t=>t.Address===email),'Wrong message recipient');
 const token=message.Text?.match(/http:\/\/localhost:5173\/nuova-password#token=([A-Za-z0-9_-]{43})(?![A-Za-z0-9_-])/u)?.[1];
 check(token,'Recovery link missing or invalid');
 const link=`http://localhost:5173/nuova-password#token=${token}`;
 check(typeof message.HTML==='string'&&message.HTML.includes(`<strong>${key}</strong>`),'HTML nickname missing');
 check(message.HTML.split(`href="${link}"`).length===3,'HTML reset button or fallback link missing');
 check(message.HTML.includes('<strong>15 minuti</strong>')&&message.HTML.includes('Reimposta Password'),'HTML expiry or button missing');
 check(!/\{\{(?:nickname|resetUrl|expirationMinutes)\}\}/u.test(message.HTML),'Template placeholder not resolved');
 check((await recovery.request('/api/auth/reset-password','POST',{token,newPassword})).status===204,'Reset failed');
 check((await original.request('/api/auth/me')).status===401,'Old session not revoked');
 check((await recovery.request('/api/auth/reset-password','POST',{token,newPassword})).status===400,'Token was reusable');
 const login=client();await login.refresh();
 check((await login.request('/api/auth/login','POST',{email,password:oldPassword})).status===401,'Old password was accepted or error contract changed');
 check((await login.request('/api/auth/login','POST',{email,password:newPassword})).status===200,'New password did not authenticate');
 check((await login.request('/api/auth/me')).status===200,'New session invalid');
 const after=await inbox('/api/v1/messages');
 check((after.messages??[]).length===1,'Unexpected additional email in fresh inbox');
 console.log('MAILPIT E2E SUCCESS: generic response, actual captured HTML and text email, local fragment, single use, old session revoked, new login.');
}
main().catch(e=>{console.error('MAILPIT E2E FAILED: '+e.message);process.exitCode=1;});

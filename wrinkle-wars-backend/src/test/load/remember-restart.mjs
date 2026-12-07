// Local isolated Docker smoke only; no secrets are printed. The runner mounts an ephemeral state directory.
import {randomUUID} from 'node:crypto';
import {writeFileSync,readFileSync,unlinkSync} from 'node:fs';
const base='http://backend:8080', file='/state/remember-fixture.json', name='WW_REMEMBER_ME';
const check=(condition,message)=>{if(!condition)throw new Error(message);};
const delay=ms=>new Promise(r=>setTimeout(r,ms));
function client(initial={}){
 const jar=new Map(Object.entries(initial));let csrf='';
 async function request(path,method='GET',body,expected=200){
  const headers={};if(jar.size)headers.Cookie=[...jar].map(([k,v])=>`${k}=${v}`).join('; ');
  if(method!=='GET'){headers['Content-Type']='application/json';headers['X-CSRF-TOKEN']=csrf;}
  const r=await fetch(base+path,{method,headers,body:body===undefined?undefined:JSON.stringify(body),signal:AbortSignal.timeout(15000)});
  check(r.status===expected,`${method} ${path}: expected ${expected}, got ${r.status}`);
  for(const header of r.headers.getSetCookie()){
   const first=header.split(';',1)[0],idx=first.indexOf('=');if(idx>0){const k=first.slice(0,idx),v=first.slice(idx+1);if(v)jar.set(k,v);else jar.delete(k);}
  }
  const text=await r.text();return text?JSON.parse(text):null;
 }
 return {jar,request,refreshCsrf:async()=>{csrf=(await request('/api/auth/csrf')).token;}};
}
async function ready(){
 const deadline=Date.now()+300000;
 while(Date.now()<deadline){try{const r=await fetch(base+'/api/public/maintenance',{signal:AbortSignal.timeout(3000)});if(r.ok){const m=await r.json();if(m.active===false)return;}}catch{}await delay(1000);}
 throw new Error('Backend not ready after restart');
}
async function before(){
 const key='restart_'+randomUUID().replaceAll('-','').slice(0,24),email=`${key}@example.org`,password=`Test${randomUUID()}A1`;
 const plain=client();await plain.refreshCsrf();const user=await plain.request('/api/auth/register','POST',{email,displayName:key,password});
 check(plain.jar.has('JSESSIONID')&&!plain.jar.has(name),'Registration session not ordinary');
 const persistent=client();await persistent.refreshCsrf();await persistent.request('/api/auth/login','POST',{email,password,rememberMe:true});
 check(persistent.jar.has(name),'Remember cookie missing');
 writeFileSync(file,JSON.stringify({id:user.id,ordinary:plain.jar.get('JSESSIONID'),remembered:persistent.jar.get(name)}),{mode:0o600,flag:'wx'});
 console.log('REMEMBER RESTART PREPARE: SUCCESS (synthetic fixture only)');
}
async function after(){
 const state=JSON.parse(readFileSync(file,'utf8'));await ready();
 const ordinary=client({JSESSIONID:state.ordinary});await ordinary.request('/api/auth/me','GET',undefined,401);
 const restored=client({[name]:state.remembered});const user=await restored.request('/api/auth/me');
 check(user.id===state.id,'Restored account mismatch');check(restored.jar.has('JSESSIONID'),'Session cookie missing after restore');
 check(restored.jar.has(name)&&restored.jar.get(name)!==state.remembered,'Remember token did not rotate');
 const successor=restored.jar.get(name);await restored.refreshCsrf();await restored.request('/api/auth/logout','POST',undefined,204);
 check(!restored.jar.has(name),'Cookie was not cleared');
 await client({[name]:successor}).request('/api/auth/me','GET',undefined,401);
 unlinkSync(file);console.log('REMEMBER RESTART SMOKE: SUCCESS (ordinary session lost; persistent session restored, rotated and revoked)');
}
try{if(process.argv[2]==='before')await before();else if(process.argv[2]==='after')await after();else throw new Error('Invalid isolated test phase');}
catch(e){console.error('REMEMBER RESTART SMOKE FAILED: '+(e instanceof Error?e.message:'Unknown error'));process.exitCode=1;}

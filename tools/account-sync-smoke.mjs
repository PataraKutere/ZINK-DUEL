import assert from 'node:assert/strict';
import {readFileSync,writeFileSync,mkdtempSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {spawnSync} from 'node:child_process';
import {webcrypto} from 'node:crypto';
const source=readFileSync('worker/worker.mjs','utf8');
const core=source.split('/* AUTH_V2_START */')[1].split('/* AUTH_V2_END */')[0];
const pre=String.raw`
const randomHex=()=>authHex(crypto.getRandomValues(new Uint8Array(24)));
const validToken=t=>typeof t==='string'&&/^[a-f0-9]{48}$/.test(t);
const accountHash=async s=>authHex(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s)));
const normalizeProfile=p=>({...p}),newProfile=()=>({name:'Guest',elo:1000,history:[]}),storedPrefs=p=>p?.controls?p:null,ratingRank=()=> 'TEST';
const json=(v,status=200)=>Response.json(v,{status});
`;
const api=new Function('crypto',pre+core+';return {authRegistry,authResolve,randomHex}')(webcrypto);
const data=new Map();const st={get:async k=>structuredClone(data.get(k)),put:async(k,v)=>data.set(k,structuredClone(v)),delete:async k=>data.delete(k),transaction:async fn=>fn(st)};
const call=async d=>{let r=await api.authRegistry(st,d);return {status:r.status,...await r.json()}};
const prefs={controls:{sens:1.5},menu:{},extras:{soundOn:false}},guest=api.randomHex(),ip='test-a';
let r=await call({action:'register',token:guest,username:'Tester',password:'test-password-1',prefs,ip});
assert.equal(r.status,200);assert.equal(r.profile.loginName,'tester');assert.equal(r.profile.credentials,undefined);assert.equal(await api.authResolve(st,r.token),guest);assert.equal(await api.authResolve(st,guest),null);assert.equal(JSON.stringify(data.get('p:'+guest)).includes('test-password-1'),false);
const session=r.token,owner=r.profile.profileRef;
assert.equal((await call({action:'register',token:api.randomHex(),username:'tester',password:'test-password-2',prefs,ip})).status,409);
assert.equal((await call({action:'loginPassword',token:api.randomHex(),username:'tester',password:'wrong-password',ip})).status,401);
r=await call({action:'loginPassword',token:api.randomHex(),username:'tester',password:'test-password-1',ip});assert.equal(r.status,200);assert.notEqual(r.token,session);assert.equal(r.profile.prefs.extras.soundOn,false);
r=await call({action:'save',token:guest,owner,revision:0,prefs:{...prefs,controls:{sens:2}}});assert.equal(r.revision,1);
r=await call({action:'save',token:guest,owner,revision:0,prefs});assert.equal(r.status,409);assert.equal(r.profile.prefs.controls.sens,2);
assert.equal((await call({action:'save',token:guest,owner:'other-profile',revision:1,prefs})).status,403);
await call({action:'logout',raw:session});assert.notEqual(await api.authResolve(st,session),guest);
const old=api.randomHex();r=await call({action:'create',token:old,prefs,ip:'legacy'});let legacyKey=r.key;data.get('p:'+old).elo=1500;
r=await call({action:'migrate',token:api.randomHex(),key:legacyKey,username:'OldUser',password:'new-password-1',prefs,ip:'legacy'});assert.equal(r.status,200);assert.equal(r.profile.elo,1500);assert.equal(await api.authResolve(st,old),null);assert.equal((await call({action:'login',token:api.randomHex(),key:legacyKey,ip:'legacy'})).status,401);
for(let i=0;i<10;i++)assert.equal((await call({action:'loginPassword',token:api.randomHex(),username:'tester',password:'bad-password',ip:'rate-test'})).status,401);
assert.equal((await call({action:'loginPassword',token:api.randomHex(),username:'tester',password:'bad-password',ip:'rate-test'})).status,429);
const dir=mkdtempSync(join(tmpdir(),'zink-account-'));
for(const [label,html] of [['web',JSON.parse(source.slice(source.indexOf('const page=')+11,source.indexOf(';\n',source.indexOf('const page='))))],['offline',readFileSync('app/src/main/assets/offline/index.html','utf8')]]){
 let i=0;for(const script of html.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)){if(script[0].startsWith('<script type="importmap"'))continue;let f=join(dir,label+(i++)+'.mjs');writeFileSync(f,script[1]);let check=spawnSync(process.execPath,['--check',f],{encoding:'utf8'});assert.equal(check.status,0,check.stderr)}
 assert.ok(html.includes('ACCOUNT_V2_START'));assert.ok(!html.includes('48 karakterli giriş anahtarı'));
}
const check=spawnSync(process.execPath,['--check','worker/worker.mjs'],{encoding:'utf8'});assert.equal(check.status,0,check.stderr);
console.log('Account smoke and syntax OK');

const fs=require('node:fs'),assert=require('node:assert/strict'),vm=require('node:vm');
const native=fs.readFileSync('app/src/main/java/com/zink/duel/MainActivity.java','utf8');
const version=fs.readFileSync('app/build.gradle','utf8').match(/versionName "([^"]+)"/)[1];
const apk=fs.readFileSync('app/src/main/assets/offline/index.html','utf8');
const web=JSON.parse(fs.readFileSync('worker/worker.mjs','utf8').match(/^const page=(.*);$/m)[1]);
for(const [name,html] of [['apk',apk],['web',web]]){
 const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];
 new vm.Script(script);
 const nodes=new Map(),listeners=[],timers=new Map();let serial=0,hostCalls=0,joinCalls=0,polls=0,approved=0,rejected=0,opened=0;
 function node(id){if(!nodes.has(id))nodes.set(id,{hidden:false,disabled:false,children:[],value:'',textContent:'',replaceChildren(){this.children=[]}});return nodes.get(id);}
 const bridge={stopLanScan(){},stopLan(){},stop(){},hostLanDirect(v){assert.equal(v,version);hostCalls++},joinLan(code,v){assert.equal(v,version);assert.equal(code,'ABCDEFGHJ');joinCalls++},requestLanInvite(){polls++},approveLan(){approved++},rejectLan(){rejected++}};
 const timer=(f,t)=>{let id=++serial;timers.set(id,{f,t});return id};
 const c={window:{ZinkLocal:bridge},nearbySession:null,$:node,nearbyStatus:v=>node('status').textContent=v,nearbyCode:s=>s.replace(/[- ]/g,''),nearbyFormatCode:s=>s.match(/.{1,3}/g).join('-'),mapChoice:0,gun:0,weaponPrefs:()=>({skin:0}),nearbyChannel:(n,dc)=>{n.dc=dc;dc.onopen=()=>{n.connected=true;opened++}},addEventListener:(kind,fn)=>listeners.push(fn),setInterval:timer,setTimeout:timer,clearTimeout:id=>timers.delete(id),clearInterval:id=>timers.delete(id)};
 vm.createContext(c);
 const section=(a,b)=>script.slice(script.indexOf(a),script.indexOf(b,script.indexOf(a)));
 vm.runInContext(section('function nearbyInviteUi','function nearbyExitPanel'),c);
 vm.runInContext(section('function nearbyNativeAvailable','function nearbyChannel(n,dc)'),c);
 const emit=(kind,value='')=>listeners.forEach(fn=>fn({detail:{kind,value}}));
 const runTimer=ms=>{for(const [id,x] of [...timers])if(x.t===ms&&timers.has(id)){timers.delete(id);x.f()}};
 c.nearbyLanHost();c.nearbyLanHost();assert.equal(hostCalls,1);assert.equal(node('nearbyPanel').hidden,false);
 runTimer(750);assert.equal(polls,1);emit('lan-url','http://192.168.1.2:37821/join/token');emit('lan-code','bad');assert.equal(c.nearbySession.code,undefined);emit('lan-code','ABCDEFGHJ');assert.equal(node('nearbyRoomCode').textContent,'ABC-DEF-GHJ');runTimer(12000);assert(c.nearbySession);emit('lan-open');emit('lan-open');assert.equal(opened,1);assert(c.nearbySession.connected);
 c.nearbyResetPanel('reset');c.nearbyLanHost();runTimer(12000);assert.equal(c.nearbySession,null);assert.equal(node('nearbyLanHost').disabled,false);assert.equal(node('nearbyPanel').hidden,false);assert.match(node('status').textContent,/ODA KODU ALINAMADI/);
 c.nearbyLanHost();emit('lan-error','oda dolu');assert.equal(c.nearbySession,null);
 c.nearbyNativeJoin('ABC-DEF-GHJ');assert.equal(joinCalls,1);runTimer(40000);assert.equal(c.nearbySession,null);assert.match(node('status').textContent,/ZAMAN AŞIMI/);
 console.log('PASS '+name+': matching version, duplicate start, callback retry, code validation, automatic join, host/guest timeout, stable panel');
}
assert.match(native,/if\(nativeOfflinePage\(\)\|\|versionMatches\(version\)\)\{startLan\(\);return;\}/);
assert.match(native,/if\(!nativeOfflinePage\(\)&&!versionMatches\(version\)\)/);
assert.match(native,/public void requestLanInvite\(\)/);
console.log('PASS native offline fallback is terminal, not a reload loop');
assert(!native.includes('public void approveLan()'));
assert(native.includes('protected void onNewIntent'));
assert(native.includes('LanCode.parse(u.getQueryParameter'));
for(const [name,html] of [['apk',apk],['web',web]]){
 const script=html.match(/<script>([\s\S]*?)<\/script>/)[1],section=script.slice(script.indexOf('function validPrivateInvite'),script.indexOf('function nearbyInvite()'));
 const c={URLSearchParams,location:{search:'?roomInvite=EABC23',pathname:'/invite'},history:{replaceState(){c.cleaned=true}},screen:'menu',accountGate:null,innerWidth:800,innerHeight:400,document:{hidden:false,querySelector:()=>({click(){c.modeSelected=true}})},window:{},gpu:{},nativeOfflinePage:()=>false,nearbyLanGuest:()=>false,nearbyNativeAvailable:()=>true,nearbySession:null,closeRoom(){},connect(a,b,invite){assert.equal(invite,true);c.joined=(c.joined||0)+1},$:()=>c.input,setInterval(fn){c.tick=fn;return 1},clearInterval(){c.stopped=true},input:{value:''}};
 vm.createContext(c);vm.runInContext(section,c);
 assert.equal(c.privateInviteUrl('EABC23'),'https://zink-duel.28berat28.workers.dev/invite?roomInvite=EABC23');
 assert.equal(c.privateInviteUrl('RABC2345'),'');assert.equal(c.privateInviteUrl('https://evil'),'');
 assert.equal(c.readQuickInvite('?lanJoin=ABCDEFGHJ',false).kind,'nativeLan');
 assert.equal(c.readQuickInvite('?nearby=ABCDEFGHJK',false).kind,'nearby');
 assert.equal(c.readQuickInvite('',true).kind,'browserLan');
 assert.equal(c.readQuickInvite('?roomInvite=../../',false),null);
 c.launchQuickInvite();c.innerWidth=400;c.innerHeight=800;c.tick();assert(!c.joined);c.innerWidth=800;c.innerHeight=400;c.accountGate={};c.tick();assert(!c.joined);c.accountGate=null;c.tick();assert.equal(c.joined,1);assert(c.modeSelected&&c.cleaned&&c.stopped);assert.equal(c.input.value,'EABC23');
 console.log('PASS '+name+': trusted link parsing, malformed/ranked rejection, rotate/account wait and automatic online entry');
}
(async()=>{
 const {DuelRoom,default:worker}=await import('../worker/worker.mjs');
 const landing=await worker.fetch(new Request('https://zink-duel.28berat28.workers.dev/invite?roomInvite=EABC23'),{});
 assert.equal(landing.status,200);assert((await landing.text()).includes('launchQuickInvite'));
 const empty=new DuelRoom({},{});
 const req=new Request('https://zink-duel.28berat28.workers.dev/room/EABC23?invite=1',{headers:{Upgrade:'websocket'}});
 assert.equal((await empty.fetch(req)).status,404);
 empty.slots=[{ws:{}},{ws:{}}];assert.equal((await empty.fetch(req)).status,409);
 console.log('PASS expired and full private invitations cannot create or enter a new room');
})().catch(e=>{console.error(e);process.exitCode=1});

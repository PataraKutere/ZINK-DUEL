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
 runTimer(750);assert.equal(polls,1);emit('lan-url','http://192.168.1.2:37821/join/token');emit('lan-code','bad');assert.equal(c.nearbySession.code,undefined);emit('lan-code','ABCDEFGHJ');assert.equal(node('nearbyRoomCode').textContent,'ABC-DEF-GHJ');runTimer(12000);assert(c.nearbySession);emit('lan-request','peer');assert.equal(node('nearbyAdmission').hidden,false);c.nearbyLanAdmission(true);assert.equal(approved,1);emit('lan-open');emit('lan-open');assert.equal(opened,1);runTimer(8000);assert(c.nearbySession.connected);
 c.nearbyResetPanel('reset');c.nearbyLanHost();runTimer(12000);assert.equal(c.nearbySession,null);assert.equal(node('nearbyLanHost').disabled,false);assert.equal(node('nearbyPanel').hidden,false);assert.match(node('status').textContent,/ODA KODU ALINAMADI/);
 c.nearbyLanHost();emit('lan-code','ABCDEFGHJ');emit('lan-request','peer');c.nearbyLanAdmission(false);assert.equal(rejected,1);emit('lan-error','reddedildi');assert.equal(c.nearbySession,null);
 c.nearbyNativeJoin('ABC-DEF-GHJ');assert.equal(joinCalls,1);runTimer(40000);assert.equal(c.nearbySession,null);assert.match(node('status').textContent,/ZAMAN AŞIMI/);
 c.nearbyLanHost();emit('lan-code','ABCDEFGHJ');emit('lan-request','peer');runTimer(27000);assert.equal(c.nearbySession,null);assert.match(node('status').textContent,/ONAY SÜRESİ DOLDU/);
 console.log('PASS '+name+': matching version, duplicate start, callback retry, code validation, approval, rejection, host/guest/admission timeout, stable panel');
}
assert.match(native,/if\(nativeOfflinePage\(\)\|\|versionMatches\(version\)\)\{startLan\(\);return;\}/);
assert.match(native,/if\(!nativeOfflinePage\(\)&&!versionMatches\(version\)\)/);
assert.match(native,/public void requestLanInvite\(\)/);
console.log('PASS native offline fallback is terminal, not a reload loop');

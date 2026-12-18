const assert=require('node:assert/strict'), fs=require('node:fs'), vm=require('node:vm');
const html=fs.readFileSync('app/src/main/assets/offline/index.html','utf8');
const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];
const core=script.slice(0,script.indexOf('const $=id=>document'));
const nearby=script.slice(script.indexOf('function nearbySkinFor'),script.indexOf('async function nearbyInspectLink'));
const channel=script.slice(script.indexOf('function nearbyChannel'),script.indexOf('async function nearbyGather'));
const program=new vm.Script(core+'\nvar nearbySession=null;\n'+nearby+'\n'+channel);
let clock=1000,id=0;const timers=new Map(),messages=[];
function timer(fn,delay,repeat){let key=++id;timers.set(key,{fn,at:clock+delay,delay:repeat?delay:0});return key;}
function flush(){for(let n=0;messages.length;n++){assert(n<10000,'transport recursion');messages.shift()();}}
function advance(ms){
 const target=clock+ms;
 while(true){let entry=[...timers].sort((a,b)=>a[1].at-b[1].at)[0];if(!entry||entry[1].at>target)break;
  let [key,t]=entry;clock=t.at;if(t.delay)t.at+=t.delay;else timers.delete(key);t.fn();flush();}
 clock=target;flush();
}
function make(host){
 const states=[],events=[],els=new Map();
 const ctx={window:{},document:{body:{classList:{add(){}}}},$:id=>{if(!els.has(id))els.set(id,{});return els.get(id);},
 performance:{now:()=>clock},setTimeout:(f,d)=>timer(f,d,false),setInterval:(f,d)=>timer(f,d,true),clearTimeout:k=>timers.delete(k),clearInterval:k=>timers.delete(k),
 gun:host?3:4,mapChoice:0,weaponPrefs:()=>({skin:'original'}),
 connect:(_,a)=>{a.onopen=()=>{};a.onmessage=e=>{const m=JSON.parse(e.data);events.push(m);if(m.type==='state')states.push(m.w);};a.onclose=()=>events.push({type:'closed'});}};
 vm.createContext(ctx);program.runInContext(ctx);ctx.nearbyPaint=()=>{};ctx.nearbyInspectLink=()=>{};
 ctx.nearbySession={host,connected:false,started:false,lan:true,lobby:{map:0,best:1,guns:[3,4],skins:['original','original'],ready:[false,false],countdown:false},ping:null};
 return {ctx,n:ctx.nearbySession,states,events};
}
const H=make(true),G=make(false);
function wire(a,b){return {readyState:'open',bufferedAmount:0,send(data){messages.push(()=>b.n.dc.onmessage?.({data}));},close(){this.readyState='closed';}};}
H.ctx.nearbyChannel(H.n,wire(H,G));G.ctx.nearbyChannel(G.n,wire(G,H));
H.n.dc.onopen();G.n.dc.onopen();flush();assert(H.n.connected&&G.n.connected);
H.ctx.nearbyAction({type:'config',map:2,best:3,gun:3,skin:'crimson'});flush();
G.ctx.nearbyAction({type:'config',map:5,best:5,gun:4,skin:'gold'});flush();
assert.equal(H.n.lobby.map,2);assert.equal(G.n.lobby.best,3);assert.equal(H.n.lobby.skins[1],'gold');
H.ctx.nearbyAction({type:'ready',value:true});G.ctx.nearbyAction({type:'ready',value:true});flush();advance(1000);
G.ctx.nearbyAction({type:'config',gun:5});flush();advance(2500);assert(!H.n.started&&!G.n.started);
H.ctx.nearbyAction({type:'ready',value:true});G.ctx.nearbyAction({type:'ready',value:true});flush();advance(3100);
assert(H.n.started&&G.n.started);assert.equal(H.n.state.series.best,3);assert.equal(H.n.state.p[1].gun,5);assert(H.states.length>0&&G.states.length>0);
advance(1700);assert.equal(H.n.state.phase,'fight');
assert.equal(H.ctx.matchGunSkin(3),'crimson');assert.equal(G.ctx.matchGunSkin(5),'gold');
assert.equal(G.ctx.matchGunSkin(3),'original');
H.n.adapter.send(JSON.stringify({seq:1,round:1,series:1,skin:'original',skinGun:3}));
const before={x:H.n.state.p[1].x,y:H.n.state.p[1].y};
G.n.adapter.send(JSON.stringify({seq:1,round:1,series:1,y:1,x:0,skin:'original',skinGun:5}));flush();advance(180);
for(const state of [H.n.state,G.states.at(-1)]){assert.equal(state.p[0].skin,'crimson');assert.equal(state.p[1].skin,'gold')}
assert.equal(H.n.seq[1],1);assert(Math.hypot(H.n.state.p[1].x-before.x,H.n.state.p[1].y-before.y)>.01,'guest moves in authoritative simulation');
G.n.adapter.send(JSON.stringify({seq:1,round:1,series:1,x:99}));flush();assert.equal(H.n.seq[1],1);assert.equal(H.n.inputs[1].x,0);
G.n.adapter.send(JSON.stringify({type:'menuPause',active:true}));flush();const time=H.n.state.time;advance(300);assert.equal(H.n.state.time,time);assert(G.events.some(e=>e.type==='menuPaused'&&e.owners[1]));
G.n.adapter.send(JSON.stringify({type:'menuPause',active:false}));flush();advance(100);assert(H.n.state.time<time);
G.n.adapter.send(JSON.stringify({type:'ping',t:clock}));flush();assert(G.events.some(e=>e.type==='pong'));
H.n.state.phase='over';H.n.state.winner=0;advance(100);assert.equal(H.n.state.series.score[0],1);advance(5600);assert.equal(H.n.state.series.index,2);assert.equal(H.n.state.p[1].skin,'gold');assert.equal(H.n.state.p[0].skin,'crimson');console.log('PASS LAN skins for both peers after input and BO3 transition');
H.n.state.phase='over';H.n.state.winner=0;advance(100);assert(H.n.state.series.done);assert.equal(H.n.state.series.winner,0);assert(G.states.at(-1).series.done);
G.n.dc.onclose();assert(G.events.some(e=>e.type==='closed'));assert.equal(G.n.adapter.readyState,3);
console.log('PASS two-peer LAN game simulation: lobby, ready reset, BO3, movement, stale input, pause, ping, series and disconnect');

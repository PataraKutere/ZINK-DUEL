const assert=require('node:assert/strict'), fs=require('node:fs'), vm=require('node:vm'), {spawn}=require('node:child_process'), readline=require('node:readline');
const htmlPath='app/src/main/assets/offline/index.html';
const script=fs.readFileSync(htmlPath,'utf8').match(/<script>([\s\S]*?)<\/script>/)[1];
const core=script.slice(0,script.indexOf('const $=id=>document'));
const nearby=script.slice(script.indexOf('function nearbySkinFor'),script.indexOf('async function nearbyInspectLink'));
const channel=script.slice(script.indexOf('function nearbyChannel'),script.indexOf('async function nearbyGather'));
const program=new vm.Script(core+'\nvar nearbySession=null;\n'+nearby+'\n'+channel);
const child=spawn('java',['-cp',process.argv[2]||'/tmp/zink-lan-test','com.zink.duel.LanProtocolHarness',htmlPath],{stdio:['pipe','pipe','inherit']});
const events=[],errors=[],timers=new Set();
let ended=false;
child.on('exit',code=>{ended=true;if(code!==0)errors.push('Java exited '+code)});
function command(kind,data){child.stdin.write(kind+(data===undefined?'':'\t'+Buffer.from(data).toString('base64'))+'\n')}
function timeout(f,d){const t=setTimeout(f,d);timers.add(t);return t}
function interval(f,d){const t=setInterval(f,d);timers.add(t);return t}
function make(host){
 const states=[],messages=[],els=new Map();
 const ctx={window:{},document:{body:{classList:{add(){}}}},$:id=>{if(!els.has(id))els.set(id,{});return els.get(id);},
 performance,setTimeout:timeout,setInterval:interval,clearTimeout,clearInterval,gun:host?3:4,mapChoice:0,weaponPrefs:()=>({skin:'original'}),
 connect:(_,a)=>{a.onopen=()=>{};a.onmessage=e=>{let m=JSON.parse(e.data);messages.push(m);if(m.type==='state')states.push(m.w);};a.onclose=()=>messages.push({type:'closed'})}};
 vm.createContext(ctx);program.runInContext(ctx);ctx.nearbyPaint=()=>{};ctx.nearbyInspectLink=()=>{};
 const n=ctx.nearbySession={host,connected:false,started:false,lan:true,lobby:{map:0,best:1,guns:[3,4],skins:['original','original'],ready:[false,false],countdown:false},ping:null};
 const dc={readyState:'connecting',bufferedAmount:0,send(data){command(host?'host-send':'guest-send',data)},close(){this.readyState='closed';if(!host)command('guest-close')}};
 ctx.nearbyChannel(n,dc);return {ctx,n,dc,states,messages};
}
const H=make(true),G=make(false);
readline.createInterface({input:child.stdout}).on('line',line=>{
 const split=line.indexOf('\t');if(split<0)return;const kind=line.slice(0,split),data=Buffer.from(line.slice(split+1),'base64').toString();events.push(kind);
 try{
  if(kind==='lan-open'){H.dc.readyState='open';H.dc.onopen()}
  else if(kind==='guest-open'){G.dc.readyState='open';G.dc.onopen()}
  else if(kind==='lan-message')H.dc.onmessage({data})
  else if(kind==='guest-message')G.dc.onmessage({data})
  else if(kind==='lan-close'){H.dc.readyState='closed';H.dc.onclose()}
  else if(kind==='guest-close'){G.dc.readyState='closed';G.dc.onclose()}
  else if(kind==='guest-error'||kind==='transport-error'||kind==='lan-error')errors.push(kind+': '+data);
 }catch(e){errors.push(String(e.stack||e))}
});
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function waitFor(test,name,limit=8000){let until=Date.now()+limit;while(!test()){if(errors.length||ended||Date.now()>until)throw Error(name+' · '+errors.join('; '));await sleep(20)}if(errors.length)throw Error(errors.join('; '))}
(async()=>{
 try{
  await waitFor(()=>events.includes('page-verified'),'offline page served with CSP');
  command('connect');await waitFor(()=>events.includes('lan-request'),'approval requested');
  await sleep(150);assert(!H.n.connected&&!G.n.connected);command('approve');
  await waitFor(()=>H.n.connected&&G.n.connected,'approved real WebSocket connection');
  H.ctx.nearbyAction({type:'config',map:2,best:3,gun:3});
  await waitFor(()=>G.n.lobby.map===2&&G.n.lobby.best===3,'host configuration delivered');
  G.ctx.nearbyAction({type:'config',map:5,best:5,gun:5,skin:'gold'});
  await waitFor(()=>H.n.lobby.guns[1]===5&&G.n.lobby.guns[1]===5,'guest configuration delivered');
  assert.equal(H.n.lobby.map,2);assert.equal(H.n.lobby.best,3);
  H.ctx.nearbyAction({type:'ready',value:true});G.ctx.nearbyAction({type:'ready',value:true});
  await waitFor(()=>H.n.started&&G.n.started&&G.states.length>0,'synchronized start');
  await waitFor(()=>H.n.state.phase==='fight'&&G.states.at(-1).phase==='fight','real match start');
  const pos={x:H.n.state.p[1].x,y:H.n.state.p[1].y};
  G.n.adapter.send(JSON.stringify({seq:1,round:1,series:1,x:0,y:1}));
  await waitFor(()=>H.n.seq[1]===1&&Math.hypot(H.n.state.p[1].x-pos.x,H.n.state.p[1].y-pos.y)>.015,'guest movement on host');
  await waitFor(()=>Math.hypot(G.states.at(-1).p[1].x-pos.x,G.states.at(-1).p[1].y-pos.y)>.015,'authoritative movement returns to guest');
  G.n.adapter.send(JSON.stringify({type:'menuPause',active:true}));await waitFor(()=>H.n.pauses[1]&&G.messages.some(m=>m.type==='menuPaused'&&m.owners[1]),'pause synchronized');
  const time=H.n.state.time;await sleep(150);assert.equal(H.n.state.time,time);
  G.n.adapter.send(JSON.stringify({type:'menuPause',active:false}));await waitFor(()=>H.n.state.time<time,'pause released');
  G.n.adapter.send(JSON.stringify({type:'ping',t:performance.now()}));await waitFor(()=>G.messages.some(m=>m.type==='pong'),'ping returned');
  H.n.state.phase='over';H.n.state.winner=0;await waitFor(()=>G.states.at(-1).series.score[0]===1,'first BO3 game result');
  await waitFor(()=>G.states.at(-1).series.index===2,'next BO3 game synchronized',9000);
  H.n.state.phase='over';H.n.state.winner=0;await waitFor(()=>G.states.at(-1).series.done,'BO3 result');
  command('guest-close');await waitFor(()=>events.includes('lan-close')&&H.messages.some(m=>m.type==='closed'),'disconnect delivered');
  assert.equal(errors.length,0);console.log('PASS native Java guest + host WebSocket, approval, two-client game, movement, pause, ping, BO3 and disconnect');
 }catch(e){console.error(e.stack||e);process.exitCode=1}
 finally{for(const t of timers){clearInterval(t);clearTimeout(t)}if(!ended){command('stop');child.stdin.end();setTimeout(()=>{if(!ended)child.kill()},500).unref()}}
})();

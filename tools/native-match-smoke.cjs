const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const offline=fs.readFileSync('app/src/main/assets/offline/index.html','utf8');
const worker=fs.readFileSync('worker/worker.mjs','utf8');
const start=worker.indexOf('const page=')+11;
const match=worker.slice(start).match(/^("(?:[^"\\]|\\.)*")/);assert(match);
for(const [name,html] of [['apk',offline],['web',JSON.parse(match[1])]]){
 const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];new vm.Script(script);
 let time=0,ack=0,visible=false,stopped=0,meshCalls=[],frames=[],storage=new Map(),reject=false;
 let mesh=new Float32Array(30),newMap=new Float32Array(60),light=new Uint8Array(16);
 let currentMap=mesh,gunMesh=new Float32Array(30),drawCount=0;
 const bridge={nativeMatchVersion:()=>1,startNativeMatch:()=>ack,nativeMatchMesh:(session,slot,rev,total,offset,encoded)=>{meshCalls.push({slot,rev,total,offset,bytes:Buffer.from(encoded,'base64').length});return true},nativeMatchFrame:(session,raw)=>{frames.push(JSON.parse(raw));return !reject},stopNativeMatch:()=>stopped++,nativeMatchDrawCount:()=>drawCount,nativeMatchSwapInterval:()=>0,nativeMatchResolution:()=>{}};
 const cam={eye:[0,0,0],right:[1,0,0],forward:[0,1,0],up:[0,0,1],focal:[1,1],zoom:0},ident=[1,0,0,0,1,0,0,0,1];
 const ctx={window:{ZinkLocal:bridge},document:{documentElement:{classList:{contains:name=>name==='duel-native-match'&&visible,toggle:(name,on)=>visible=on}},body:{classList:{remove(){}}}},performance:{now:()=>time},localStorage:{getItem:k=>storage.get(k)},Math,Array,Float32Array,Uint8Array,btoa:s=>Buffer.from(s,'binary').toString('base64'),console:{warn(){}},addEventListener(){},screen:'game',w:{mode:'practice'},glCanvas:{width:800,height:400},ww:800,hh:400,stopThreeWorld(){},hideThreeGun(){},cachedArena:()=>currentMap,threeWorldState:(p,q,t,override,team,native)=>({cam:override||cam,data:currentMap,enemy:mesh,enemyTransform:{matrix:ident,offset:[1,2,3]},decals:mesh,fx:new Float32Array(30),baked:{pixels:light,width:2,height:2},light:{sun:[0,0,1],tint:[1,1,1],fog:[.5,.5,.5],ambient:.5}}),matchGunSkin:()=>'original',controlPrefs:{character:'default'},localGunVertices:()=>gunMesh,vmPose:()=>({}),gunMatrix:()=>ident};
 vm.createContext(ctx);vm.runInContext(script.slice(script.indexOf('var nativeMatchState='),script.indexOf('function drawGPU(')),ctx);
 const opt={ox:0,oy:0,oz:1,f:400},pose={active:false,bolt:0};
 assert.equal(ctx.nativeMatchPrepare({},null,0,null,null),false);assert.equal(visible,false);
 ack=1;time=10;assert.equal(ctx.nativeMatchPrepare({},null,0,null,null),false);ctx.nativeMatchCaptureGun(0,pose,opt,null);ctx.nativeMatchSubmit();
 assert.equal(frames.length,1);assert.equal(frames[0].meshes.filter(Boolean).length,6);assert.equal(visible,false);
 ack=2;time=20;assert.equal(ctx.nativeMatchPrepare({},null,.01,null,null),true);assert.equal(visible,true);
 ctx.nativeMatchCaptureGun(0,pose,opt,null);ctx.nativeMatchSubmit();assert.equal(meshCalls.filter(c=>c.slot===0).length,1);assert.equal(meshCalls.filter(c=>c.slot===4).length,1);
 for(const mode of ['bot','nearby','lan','online']){ctx.w.mode=mode;ack++;time+=10;assert.equal(ctx.nativeMatchPrepare({},null,time/1000,null,null),true);ctx.nativeMatchSubmit();assert.equal(ctx.window.duelNativeMatch.gameMode,mode);assert.equal(frames.at(-1).meshes[4],0)}
 currentMap=newMap;ctx.screen='replay';ack++;time+=10;let replay={...cam,eye:[3,2,1]};assert(ctx.nativeMatchPrepare({},null,1,replay,false));ctx.nativeMatchSubmit();assert.deepEqual(frames.at(-1).camera.slice(0,3),[3,2,1]);assert.equal(meshCalls.filter(c=>c.slot===0).length,2);
 ack++;time+=10;reject=true;ctx.nativeMatchPrepare({},null,2,null,null);ctx.nativeMatchSubmit();assert.equal(visible,false);assert(stopped>0);assert.equal(ctx.nativeMatchPrepare({},null,2,null,null),false);
 assert(script.includes('if(nativeMatchPrepare(p,q,t,overrideCam,replayTeam))return nativeMatchPending.f.cam'));
 assert(script.includes('if(nativeMatchPending){nativeMatchCaptureGun'));
 console.log('PASS',name,'default native match handover, mesh revisions, bot/LAN/online, replay and failure fallback');
}

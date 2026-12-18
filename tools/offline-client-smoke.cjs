const assert=require('node:assert/strict'), fs=require('node:fs'), vm=require('node:vm');
const html=fs.readFileSync('app/src/main/assets/offline/index.html','utf8');
const script=html.match(/<script>([\s\S]*?)<\/script>/)[1];
new vm.Script(script); console.log('PASS offline JavaScript parses');
const start=script.indexOf('function predictLocalPosition'), end=script.indexOf('function onlineShotVisual',start);
assert(start>=0&&end>start);
const context={clamp:(v,a,b)=>Math.max(a,Math.min(b,v)),angle:a=>Math.atan2(Math.sin(a),Math.cos(a)),gunStyle:()=>({speed:4}),floorHeight:()=>0,wall:false};
context.sweepPlayerAxis=(p,d,axis)=>{if(context.wall&&axis===0)return 0;p[axis===0?'x':'y']+=d;return d;};
vm.createContext(context);vm.runInContext(script.slice(start,end),context);
const p={x:0,y:0,z:0,yaw:0,vx:0,vy:0,gun:1};
let q=context.predictLocalPosition(p,null,0,[],{x:0,y:1},.05);
assert(q.x>0&&q.vx>0);assert.equal(p.x,0);
context.wall=true;q=context.predictLocalPosition(p,null,0,[],{x:0,y:1},.05);assert.equal(q.x,0);assert.equal(q.vx,0);
context.wall=false;q=context.predictLocalPosition(p,null,0,[{x:0,y:1,dt:.05}],{x:1,y:0},.05);assert(q.x>0&&q.y>0);
console.log('PASS movement prediction forward, collision, strafe and pending input');
const native=fs.readFileSync('app/src/main/java/com/zink/duel/MainActivity.java','utf8');
assert(/public void stopLan\(\)\{runOnUiThread\(\(\)->\{if\(localOrigin\(\)\)MainActivity\.this\.stopLan\(\);/.test(native));
console.log('PASS bridge stops outer LAN room without recursion');

const uiStart=script.indexOf('function nearbyInviteUi'),uiEnd=script.indexOf('function nearbyStatus',uiStart);
const nodes=new Map();let stops=0,removed=false;
const ui={window:{ZinkLocal:{stopLanScan(){stops++},stopLan(){stops++},stop(){stops++}}},screen:'menu',nearbySession:null,clearTimeout,clearInterval,$:id=>nodes.get(id),lobby(){throw Error('menu must not reload')}};
for(let id of ['nearbyPanel','nearbyAdmission','nearbyHostInvite','nearbyCancelJoin','nearbyRoomCode'])nodes.set(id,{hidden:false,remove(){removed=true;nodes.delete(id)}});
ui.nearbySession={dc:{close(){assert.equal(ui.nearbySession,null);stops++}}};vm.createContext(ui);vm.runInContext(script.slice(uiStart,uiEnd),ui);
assert.equal(ui.window.duelNativeBack(),true);assert(removed);assert.equal(ui.nearbySession,null);assert.equal(stops,4);assert.equal(ui.window.duelNativeBack(),false);
assert(!/new android.content.Intent\(android.content.Intent.ACTION_VIEW/.test(native),'LAN join must not launch a browser');
assert(native.includes('public void joinLan(String code,String version)'));
const version=fs.readFileSync("app/build.gradle","utf8").match(/versionName "([^"]+)"/)[1];
assert(script.includes("window.ZinkLocal.joinLan(code,'"+version+"')"));
assert(script.includes("window.ZinkLocal.hostLanDirect('"+version+"')"));
assert(native.includes("if(nativeOfflinePage()||versionMatches(version))"));
assert(native.includes("if(!nativeOfflinePage()&&!versionMatches(version))"));
console.log('PASS native close/back removes panel and cancels transport; APK join stays in app');
const perf={};vm.createContext(perf);
for(const [a,b] of [['function pacedFrame','function frameTimingSummary'],['function mobileTuning','function tuneOverlay'],['function directOverlay','function render(p,q'],['function sustainedFramePressure','function resizeGPU']])vm.runInContext(script.slice(script.indexOf(a),script.indexOf(b,script.indexOf(a))),perf);
for(const hz of [30,60,90,120,144,165,240]){
 let tick={last:0,period:16.67,skip:false};for(let i=1;i<=hz*4;i++){tick=perf.pacedFrame(i*1000/hz,tick,false);assert(tick.draw)}
}
assert(script.includes("pacedFrame(now,frameClock,false)"),"offline gameplay must not skip native display callbacks");
assert(perf.directOverlay('performance',.65,true,false));assert(!perf.directOverlay('quality',1,true,false));assert(!perf.directOverlay('auto',1,true,false));assert(!perf.directOverlay('auto',.55,true,true));
let scale=1,pressure={low:0};for(let j=0;j<5;j++)scale=perf.graphicsStep(scale,perf.sustainedFramePressure(pressure,30),0).scale;
assert.equal(scale,.55);assert.equal(perf.mobileTuning('auto',scale,true).budget,760000);
console.log('PASS mobile frame scheduling, 30–240 Hz, adaptive overlay and full quality fallback');


// Native GLES is the Android match renderer; even the legacy half-rate preference must never skip frames.
for(const hz of [30,60,90,120,144,165,240,360]){
 let tick={last:0,period:16.67,skip:false};for(let i=1;i<=hz*3;i++){tick=perf.pacedFrame(i*1000/hz,tick,true);assert(tick.draw)}
}
const manifest=fs.readFileSync('app/src/main/AndroidManifest.xml','utf8');
const renderer=fs.readFileSync('app/src/main/java/com/zink/duel/NativeRenderView.java','utf8');
assert(manifest.includes('android:name=".NativeBenchmarkActivity" android:exported="false"'));
assert(native.includes('openNativeGlesTest()'));
assert(script.includes("typeof window.ZinkLocal?.nativeMatchVersion==='function'"));
assert(renderer.includes('EGL14.eglSwapInterval(display,desired)'));
assert(renderer.includes('RENDERMODE_CONTINUOUSLY'));
console.log('PASS native GLES bridge, EGL VSync request and unlimited callback scheduling');

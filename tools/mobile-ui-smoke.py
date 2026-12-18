"""Smoke-test bundled UI in Chrome. The bridge is stubbed only for LAN layout."""
from pathlib import Path
import subprocess, tempfile, shutil
chrome=shutil.which('google-chrome') or shutil.which('chromium')
assert chrome, 'Chrome required'
src=Path('app/src/main/assets/offline/index.html').read_text()
out=Path('ui-checks').resolve()
out.mkdir(exist_ok=True)
screens={
'game':"""Object.defineProperty(navigator,'maxTouchPoints',{value:5,configurable:true});controlPrefs.graphics='performance';initGPU();check(gpu);let n=nearbySession=nearbyLanState(true);n.started=true;n.lobby.skins=['gold','crimson'];let state=nearbyNewMatch(n);document.body.classList.add('duel-match-active');begin(state,0);check(matchGunSkin(gun)==='gold');render(w.p[0],w.p[1],1);check(gpu&&c===bufferContext);check([...gpu.gunBuffers.keys()].some(k=>k.includes(':gold:')));check(cv.width*cv.height<770000);check(directOverlay(controlPrefs.graphics,renderScale,true,singlePresentation()));""",

'menu':"check(document.querySelectorAll('#guns button').length>2);check($('enter').getBoundingClientRect().bottom<=innerHeight+2)",
'compare':"""document.querySelector('.loadoutHero').click();let d=$('gunComparison');check(d.open&&d.querySelectorAll('.compareRows>div').length===5);let sel=d.querySelector('select');sel.selectedIndex=1;sel.onchange();check(d.scrollWidth<=d.clientWidth+1);check(window.duelNativeBack()&&!d.open);openComparison()""",
'graphics':"""$('controlMenu').click();$('tabGraphics').click();check(!$('graphicsPane').hidden);check($('graphicsPane').querySelectorAll('[data-graphics]').length===3)""",
'lan':"""window.ZinkLocal={hostLanDirect(){},joinLan(){},scanLanRooms(){}};openNearby();check($('nearbyPanel')&&!$('nearbyPanel').hidden);let n=nearbySession=nearbyLanState(true);n.nativeLan=true;n.connected=true;n.lobby.skins=['gold','crimson'];nearbyPaint(n);check($('nearbyPreview').dataset.loadout.endsWith(':gold'));check($('nearbyRivalSkin').textContent===skinLabel('crimson'))"""
}
with tempfile.TemporaryDirectory() as temp:
 for key,action in reversed(list(screens.items())):
  page=Path(temp)/'game.html'
  profile=Path(temp)/('chrome-'+key)
  test="""<script>window.addEventListener('load',()=>{function check(x){if(!x)throw Error('UI invariant')}try{ACTION;document.body.dataset.uiTest='passed'}catch(err){document.body.dataset.uiTest='failed';document.body.dataset.reason=String(err.stack);console.error(err.stack)}})</script>""".replace('ACTION',action)
  page.write_text(src.replace('</body>',test+'</body>'))
  proc=subprocess.run([chrome,'--user-data-dir='+str(profile),'--no-first-run','--disable-dev-shm-usage','--headless','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-background-networking','--window-size=880,440','--virtual-time-budget=900','--dump-dom','--screenshot='+str(out/(key+'.png')),page.as_uri()],capture_output=True,timeout=120)
  print(key,proc.returncode,flush=True)
  if b'data-ui-test="passed"' not in proc.stdout:
   print(proc.stderr.decode(errors='replace')[-650:]);print(proc.stdout.split(b'data-reason=')[-1][:450])
   raise RuntimeError('UI test failed: '+key)

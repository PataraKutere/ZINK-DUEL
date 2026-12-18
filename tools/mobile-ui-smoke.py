"""Smoke-test bundled UI in Chrome. The bridge is stubbed only for LAN layout."""
from pathlib import Path
import subprocess, tempfile, shutil
chrome=shutil.which('google-chrome') or shutil.which('chromium')
assert chrome, 'Chrome required'
src=Path('app/src/main/assets/offline/index.html').read_text()
out=Path('ui-checks').resolve()
out.mkdir(exist_ok=True)
screens={
'menu':"check(document.querySelectorAll('#guns button').length>2);check($('enter').getBoundingClientRect().bottom<=innerHeight+2)",
'compare':"""document.querySelector('.loadoutHero').click();let d=$('gunComparison');check(d.open&&d.querySelectorAll('.compareRows>div').length===5);let sel=d.querySelector('select');sel.selectedIndex=1;sel.onchange();check(d.scrollWidth<=d.clientWidth+1)""",
'graphics':"""$('controlMenu').click();$('tabGraphics').click();check(!$('graphicsPane').hidden);check($('graphicsPane').querySelectorAll('[data-graphics]').length===3)""",
'lan':"""window.ZinkLocal={hostLanDirect(){},joinLan(){},scanLanRooms(){}};openNearby();check($('nearbyPanel')&&!$('nearbyPanel').hidden);let n=nearbySession=nearbyLanState(true);n.nativeLan=true;n.connected=true;n.lobby.skins=['gold','crimson'];nearbyPaint(n);check($('nearbyPreview').dataset.loadout.endsWith(':gold'));check($('nearbyRivalSkin').textContent===skinLabel('crimson'))"""
}
with tempfile.TemporaryDirectory() as temp:
 for key,action in screens.items():
  page=Path(temp)/'game.html'
  test="""<script>window.addEventListener('load',()=>{function check(x){if(!x)throw Error('UI invariant')}try{ACTION;document.body.dataset.uiTest='passed'}catch(err){document.body.dataset.uiTest='failed';console.error(err.stack)}})</script>""".replace('ACTION',action)
  page.write_text(src.replace('</body>',test+'</body>'))
  proc=subprocess.run([chrome,'--headless','--enable-unsafe-swiftshader','--use-angle=swiftshader','--disable-background-networking','--window-size=880,440','--virtual-time-budget=900','--dump-dom','--screenshot='+str(out/(key+'.png')),page.as_uri()],capture_output=True,timeout=35)
  print(key,proc.returncode,flush=True)
  if b'data-ui-test="passed"' not in proc.stdout:
   print(proc.stderr.decode(errors='replace')[-1400:])
   raise RuntimeError('UI test failed: '+key)

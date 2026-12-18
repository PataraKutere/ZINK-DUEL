"""Browser acceptance: both embedded web HTML and packaged APK HTML."""
import json, re, pathlib, threading, tempfile, shutil
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from functools import partial
from playwright.sync_api import sync_playwright, expect

root = pathlib.Path.cwd()
worker = (root / 'worker/worker.mjs').read_text()
web = json.loads(re.search(r'const page\s*=\s*("(?:\\.|[^"\\])*")\s*;', worker)[1])
apk = (root / 'app/src/main/assets/offline/index.html').read_text()
with tempfile.TemporaryDirectory() as tmp:
    for name, html in [('web', web), ('apk', apk)]:
        pathlib.Path(tmp, name+'.html').write_text(html)
    http = ThreadingHTTPServer(('127.0.0.1', 0), partial(SimpleHTTPRequestHandler, directory=tmp))
    threading.Thread(target=http.serve_forever, daemon=True).start()
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=shutil.which('google-chrome') or shutil.which('chromium'), args=['--enable-unsafe-swiftshader','--use-gl=angle','--use-angle=swiftshader'])
        for name in ('web','apk'):
            for width,height in [(640,360),(844,390),(1280,720),(1920,1080)]:
                page = browser.new_page(viewport={'width':width,'height':height})
                errors = []
                page.on('pageerror', lambda e: errors.append(str(e)))
                page.goto(f'http://127.0.0.1:{http.server_port}/{name}.html', wait_until='domcontentloaded')
                expect(page.locator('#menu[data-lobby-refresh="1"]')).to_be_visible(timeout=12000)
                guest=page.get_by_role('button',name='MİSAFİR GİRİŞİ',exact=True)
                try:
                    guest.wait_for(state='visible',timeout=7000)
                    guest.click()
                    expect(page.get_by_role('dialog',name='ZINK DUEL hesap')).to_have_count(0,timeout=10000)
                except Exception:
                    if page.get_by_role('dialog',name='ZINK DUEL hesap').count(): raise
                def within(selector):
                    box=page.locator(selector).bounding_box()
                    assert box and box['x']>=-1 and box['y']>=-1 and box['x']+box['width']<=width+1 and box['y']+box['height']<=height+1, (name,width,selector,box)
                for sel in ('#menu>header','#menu .modePanel','#menu .left','#menu .right','#enter','#menu .matchFooter'):
                    within(sel)
                for title, action, selector in [('Arena seç','Arena değiştir','#maps button'),('Silah seç','Silah değiştir','#guns button')]:
                    page.get_by_role('button',name=action,exact=True).click()
                    d=page.get_by_role('dialog',name=title,exact=True)
                    expect(d).to_be_visible()
                    expect(d.locator(selector).first).to_be_visible()
                    d.locator(selector).first.click()
                    expect(d).to_be_hidden()
                page.locator('#controlMenu').click()
                expect(page.locator('#controlPanel')).to_be_visible()
                within('#controlPanel .controlCard')
                page.locator('#controlClose').click()
                expect(page.locator('#controlPanel')).to_be_hidden()
                assert not errors, (name,width,errors)
                page.close()
                print('PASS',name,width,height,flush=True)
        browser.close()
    http.shutdown()

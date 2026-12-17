package com.zink.duel;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.net.Uri;
import android.view.View;
import android.widget.TextView;
public class MainActivity extends Activity {
 private WebView web;

 private static final String OFFLINE_PATH="/__native_offline__/index.html";
 private boolean offlineFallback=false;
 private boolean trustedUrl(Uri u){return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&(u.getPort()==-1||u.getPort()==443);}
 private void openOffline(){
  if(web==null||offlineFallback)return;offlineFallback=true;
  web.stopLoading();web.loadUrl("https://"+HOST+OFFLINE_PATH+"?app=1&offline=1");
 }
 private WebResourceResponse offlineAsset(Uri u){
  if(!trustedUrl(u)||!OFFLINE_PATH.equals(u.getPath()))return null;
  try{return new WebResourceResponse("text/html","UTF-8",200,"OK",java.util.Collections.singletonMap("Cache-Control","no-store"),getAssets().open("offline/index.html"));}
  catch(java.io.IOException e){return new WebResourceResponse("text/plain","UTF-8",503,"Unavailable",java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream("Offline game unavailable".getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
 }


 private static final String LOCAL_TYPE="_zinkduel._tcp.";
 private android.net.nsd.NsdManager nsd;
 private android.net.nsd.NsdManager.DiscoveryListener discovery;
 private android.net.nsd.NsdManager.RegistrationListener registration;
 private final java.util.Set<String> localRooms=new java.util.TreeSet<>();
 private final android.os.Handler localHandler=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable expireLocal=()->stopLocal();
 private void localEvent(String kind,String value){
  if(web==null)return;
  String script="window.dispatchEvent(new CustomEvent('zink-nearby-native',{detail:{kind:"+org.json.JSONObject.quote(kind)+",value:"+org.json.JSONObject.quote(value)+"}}))";
  web.evaluateJavascript(script,null);
 }
 private boolean localOrigin(){
  if(web==null||web.getUrl()==null)return false;
  Uri u=Uri.parse(web.getUrl());return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&(u.getPort()==-1||u.getPort()==443);
 }
 private void stopLocal(){
  localHandler.removeCallbacks(expireLocal);
  android.net.nsd.NsdManager.DiscoveryListener d=discovery;discovery=null;
  android.net.nsd.NsdManager.RegistrationListener r=registration;registration=null;
  if(nsd!=null){if(d!=null)try{nsd.stopServiceDiscovery(d);}catch(RuntimeException ignored){}if(r!=null)try{nsd.unregisterService(r);}catch(RuntimeException ignored){}}
  localRooms.clear();
 }
 private void publishRooms(){localEvent("rooms",new org.json.JSONArray(localRooms).toString());}
 private void scanLocal(){
  stopLocal();nsd=(android.net.nsd.NsdManager)getSystemService(NSD_SERVICE);
  if(nsd==null){localEvent("error","NSD unavailable");return;}
  discovery=new android.net.nsd.NsdManager.DiscoveryListener(){
   public void onDiscoveryStarted(String type){runOnUiThread(()->{if(discovery==this)localEvent("scan","started");});}
   public void onDiscoveryStopped(String type){}
   public void onStartDiscoveryFailed(String type,int error){runOnUiThread(()->{if(discovery==this){stopLocal();localEvent("error","Discovery "+error);}});}
   public void onStopDiscoveryFailed(String type,int error){}
   public void onServiceFound(android.net.nsd.NsdServiceInfo info){runOnUiThread(()->{if(discovery!=this)return;String name=info.getServiceName();if(name!=null&&name.matches("ZINK-[A-HJ-NP-Z2-9]{10}")){localRooms.add(name.substring(5));publishRooms();}});}
   public void onServiceLost(android.net.nsd.NsdServiceInfo info){runOnUiThread(()->{if(discovery!=this)return;String name=info.getServiceName();if(name!=null&&name.matches("ZINK-[A-HJ-NP-Z2-9]{10}")){localRooms.remove(name.substring(5));publishRooms();}});}
  };
  try{nsd.discoverServices(LOCAL_TYPE,android.net.nsd.NsdManager.PROTOCOL_DNS_SD,discovery);localHandler.postDelayed(expireLocal,60000);}catch(RuntimeException e){stopLocal();localEvent("error","Discovery unavailable");}
 }
 private void advertiseLocal(String code){
  stopLocal();nsd=(android.net.nsd.NsdManager)getSystemService(NSD_SERVICE);
  if(nsd==null){localEvent("error","NSD unavailable");return;}
  android.net.nsd.NsdServiceInfo service=new android.net.nsd.NsdServiceInfo();
  service.setServiceName("ZINK-"+code);service.setServiceType(LOCAL_TYPE);service.setPort(443);
  registration=new android.net.nsd.NsdManager.RegistrationListener(){
   public void onServiceRegistered(android.net.nsd.NsdServiceInfo info){runOnUiThread(()->{if(registration!=this){try{nsd.unregisterService(this);}catch(RuntimeException ignored){}return;}if(!("ZINK-"+code).equals(info.getServiceName())){stopLocal();localEvent("error","Room name conflict");}else localEvent("advertise","started");});}
   public void onServiceUnregistered(android.net.nsd.NsdServiceInfo info){}
   public void onRegistrationFailed(android.net.nsd.NsdServiceInfo info,int error){runOnUiThread(()->{if(registration==this){stopLocal();localEvent("error","Advertise "+error);}});}
   public void onUnregistrationFailed(android.net.nsd.NsdServiceInfo info,int error){}
  };
  try{nsd.registerService(service,android.net.nsd.NsdManager.PROTOCOL_DNS_SD,registration);localHandler.postDelayed(expireLocal,60000);}catch(RuntimeException e){stopLocal();localEvent("error","Advertise unavailable");}
 }
 
 private volatile LanRoom lanRoom;
 private int lanEpoch=0;
 private void stopLan(){lanEpoch++;LanRoom old=lanRoom;lanRoom=null;if(old!=null)old.close();}
 private void startLan(){
  stopLan();int epoch=lanEpoch;
  try(java.io.InputStream in=getAssets().open("offline/index.html");java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()){
   byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;)bytes.write(buf,0,n);
   LanRoom room=new LanRoom(bytes.toByteArray(),(kind,value)->runOnUiThread(()->{if(lanEpoch==epoch&&localOrigin())localEvent(kind,value);}));
   lanRoom=room;room.start();
  }catch(Exception e){stopLan();localEvent("lan-error","Wi-Fi veya hotspot adresi bulunamadı");}
 }
public final class LocalBridge {
  @JavascriptInterface public void hostLan(){runOnUiThread(()->{if(localOrigin())startLan();});}
  @JavascriptInterface public void sendLan(String data){LanRoom r=lanRoom;if(r!=null&&data!=null&&data.length()<=262144)r.send(data);}
  @JavascriptInterface public void stopLan(){runOnUiThread(()->{if(localOrigin())stopLan();});}
  @JavascriptInterface public void copyLan(String value){if(value==null||value.length()>180)return;runOnUiThread(()->{if(localOrigin()){android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(c!=null)c.setPrimaryClip(android.content.ClipData.newPlainText("ZINK DUEL",value));}});}

  @JavascriptInterface public void scan(){runOnUiThread(()->{if(localOrigin())scanLocal();});}
  @JavascriptInterface public void advertise(String code){if(code!=null&&code.matches("[A-HJ-NP-Z2-9]{10}"))runOnUiThread(()->{if(localOrigin())advertiseLocal(code);});}
  @JavascriptInterface public void stop(){runOnUiThread(()->{if(localOrigin())stopLocal();});}
 }

 private static final String HOST="zink-duel.28berat28.workers.dev";
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  try {
   web=new WebView(this);
   web.setOverScrollMode(View.OVER_SCROLL_NEVER);
   web.setHorizontalScrollBarEnabled(false);
   web.setVerticalScrollBarEnabled(false);
   setContentView(web);
   try { if(android.os.Build.VERSION.SDK_INT>=30){
    android.view.Display display=getDisplay();
    if(display!=null){android.view.Display.Mode current=display.getMode(),best=current;
     for(android.view.Display.Mode mode:display.getSupportedModes())if(mode.getPhysicalWidth()==current.getPhysicalWidth()&&mode.getPhysicalHeight()==current.getPhysicalHeight()&&mode.getRefreshRate()>best.getRefreshRate())best=mode;
     android.view.WindowManager.LayoutParams attrs=getWindow().getAttributes();attrs.preferredDisplayModeId=best.getModeId();getWindow().setAttributes(attrs);
    }
   }
   } catch(RuntimeException | LinkageError e){android.util.Log.w("ZinkDuel","Optional refresh preference",e);}
   WebSettings s=web.getSettings();
   s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
   s.setAllowFileAccess(false);s.setAllowContentAccess(false);
   s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
   web.setWebViewClient(new WebViewClient(){
    @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return "GET".equals(r.getMethod())?offlineAsset(r.getUrl()):null;}
    @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame()&&trustedUrl(r.getUrl())&&!OFFLINE_PATH.equals(r.getUrl().getPath()))openOffline();}
    @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e){if(r.isForMainFrame()&&trustedUrl(r.getUrl())&&!OFFLINE_PATH.equals(r.getUrl().getPath())&&e.getStatusCode()>=500)openOffline();}
    @Override public void onPageFinished(WebView v,String url){if(trustedUrl(Uri.parse(url))&&!OFFLINE_PATH.equals(Uri.parse(url).getPath()))offlineFallback=false;}

    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){Uri u=r.getUrl();return !trustedUrl(u);}
    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){showError("WebView grafik işlemi kapandı. Uygulamayı yeniden açın.");return true;}
   });
   web.setWebChromeClient(new WebChromeClient());
   web.addJavascriptInterface(new LocalBridge(),"ZinkLocal");
   web.loadUrl("https://"+HOST+"/?app=1");
   web.post(()->applyImmersive());
  } catch(RuntimeException | LinkageError e){android.util.Log.e("ZinkDuel","Startup failure",e);showError("Açılış hatası: "+e.getClass().getSimpleName()+"\n"+String.valueOf(e.getMessage()));}
 }
 private void showError(String message){stopLan();stopLocal();WebView old=web;web=null;TextView t=new TextView(this);t.setText(message);t.setTextSize(18);t.setPadding(32,32,32,32);setContentView(t);if(old!=null)try{old.destroy();}catch(RuntimeException ignored){}}
 private void applyImmersive(){try{getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}catch(RuntimeException e){android.util.Log.w("ZinkDuel","Fullscreen",e);}}
 private void signal(String name){if(web!=null)try{web.evaluateJavascript("window.dispatchEvent(new Event('"+name+"'))",null);}catch(RuntimeException e){android.util.Log.w("ZinkDuel","Lifecycle",e);}}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)applyImmersive();else signal("duel-native-input-cancel");}
 @Override protected void onPause(){stopLocal();signal("duel-native-input-cancel");if(web!=null)web.onPause();super.onPause();}
 @Override protected void onResume(){super.onResume();if(web!=null){web.onResume();signal("duel-native-resume");}}
 @Override protected void onDestroy(){stopLan();stopLocal();if(web!=null){web.destroy();web=null;}super.onDestroy();}
}

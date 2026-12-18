package com.zink.duel;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.net.Uri;
import android.view.View;
import android.widget.TextView;
public class MainActivity extends Activity {
 private WebView web;
 private android.speech.tts.TextToSpeech headshotTts;
 private boolean headshotTtsReady=false;
 private android.widget.FrameLayout gameRoot;
 private volatile NativeMatchView nativeMatch;
 private volatile boolean nativeMatchAuthorized=false;
 private volatile int requestedNativeSession=0,failedNativeSession=0;
 private boolean supportsNativeMatch(){
  android.app.ActivityManager manager=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
  return manager!=null&&manager.getDeviceConfigurationInfo().reqGlEsVersion>=0x30000;
 }
 private void closeNativeMatch(){
  requestedNativeSession=0;
  NativeMatchView old=nativeMatch;nativeMatch=null;
  if(old!=null){try{old.onPause();}catch(RuntimeException ignored){}if(gameRoot!=null)gameRoot.removeView(old);}
 }
 private void createNativeMatch(int session,boolean vsync,int width,int height){
  if(requestedNativeSession!=session||!nativeMatchAuthorized||!localOrigin()||gameRoot==null)return;
  NativeMatchView old=nativeMatch;
  if(old!=null){if(old.session==session)return;nativeMatch=null;try{old.onPause();}catch(RuntimeException ignored){}gameRoot.removeView(old);}
  try{
   if(!supportsNativeMatch())throw new IllegalStateException("GLES 3 unavailable");
   NativeMatchView view=new NativeMatchView(this,session,vsync);
   view.resizeSurface(width,height);gameRoot.addView(view,0,new android.widget.FrameLayout.LayoutParams(-1,-1));
   nativeMatch=view;
   if(android.os.Build.VERSION.SDK_INT>=35){float hz=getWindow().getAttributes().preferredRefreshRate;if(hz>0)view.setRequestedFrameRate(hz);}
   view.getHolder().addCallback(new android.view.SurfaceHolder.Callback(){
    public void surfaceCreated(android.view.SurfaceHolder holder){applyRate(holder);}
    public void surfaceChanged(android.view.SurfaceHolder holder,int format,int width,int height){applyRate(holder);}
    public void surfaceDestroyed(android.view.SurfaceHolder holder){}
    private void applyRate(android.view.SurfaceHolder holder){if(android.os.Build.VERSION.SDK_INT>=30){float hz=getWindow().getAttributes().preferredRefreshRate;try{if(hz>0&&holder.getSurface().isValid())holder.getSurface().setFrameRate(hz,android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);}catch(RuntimeException ignored){}}}
   });
  }catch(RuntimeException|LinkageError e){failedNativeSession=session;android.util.Log.e("ZinkNativeMatch","Surface fallback",e);}
 }


 private static final String OFFLINE_PATH="/__native_offline__/index.html";
 private boolean offlineFallback=false;
 private boolean trustedUrl(Uri u){return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&(u.getPort()==-1||u.getPort()==443);}
 private boolean hasValidatedInternet(){
  try{
   android.net.ConnectivityManager manager=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
   if(manager==null)return true;
   android.net.Network active=manager.getActiveNetwork();
   android.net.NetworkCapabilities caps=active==null?null:manager.getNetworkCapabilities(active);
   return caps!=null&&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)&&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
  }catch(RuntimeException e){return true;}
 }
 private boolean nativeOfflinePage(){return localOrigin()&&OFFLINE_PATH.equals(Uri.parse(web.getUrl()).getPath());}
 private void openOffline(){openOffline(false);}
 private void openOffline(boolean host){openOfflineAction(host?"&lanHost=1":"");}
 private void openOfflineAction(String action){
  if(web==null||offlineFallback&&action.isEmpty())return;offlineFallback=true;
  web.stopLoading();web.loadUrl("https://"+HOST+OFFLINE_PATH+"?app=1&offline=1"+action);
 }
 private String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "";}}
 private boolean versionMatches(String version){return version!=null&&version.equals(appVersion());}
 private void requestDirectHost(String version){
  if(!localOrigin())return;
  if(nativeOfflinePage()||versionMatches(version)){startLan();return;}
  stopLanScan();stopLan();stopLocal();openOfflineAction("&lanHost=1");
 }
 private void requestDirectJoin(String raw,String version){
  if(!localOrigin())return;
  try{
   LanCode code=LanCode.parse(raw);if(!code.address.isSiteLocalAddress())throw new IllegalArgumentException("local IP");
   if(!nativeOfflinePage()&&!versionMatches(version)){stopLanScan();stopLan();stopLocal();openOfflineAction("&lanJoin="+code.value);return;}
   startLanGuest(code);
  }catch(Exception e){localEvent("lan-error","Oda kodunu kontrol edin (9 karakter)");}
 }
 private void openOnline(){
  if(web==null||!nativeOfflinePage())return;
  // Let actual navigation determine connectivity, including Wi-Fi without Android validation.
  stopLanScan();stopLan();stopLocal();offlineFallback=false;web.stopLoading();web.loadUrl("https://"+HOST+"/?app=1");
 }
 private void requestLanHost(){
  if(!localOrigin())return;
  // Host and guest must use the same bundled game even after the live site updates.
  if(!nativeOfflinePage()){stopLanScan();stopLan();stopLocal();openOffline(true);return;}
  startLan();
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
 
 
 private static final String LAN_TYPE="_zinklan._tcp.";
 private android.net.nsd.NsdManager.RegistrationListener lanRegistration;
 private android.net.nsd.NsdManager.DiscoveryListener lanDiscovery;
 private final java.util.Map<String,String> lanFound=new java.util.LinkedHashMap<>();
 private int lanScanEpoch=0;
 private void stopLanScan(){
  lanScanEpoch++;lanFound.clear();
  android.net.nsd.NsdManager.DiscoveryListener d=lanDiscovery;lanDiscovery=null;
  if(d!=null&&nsd!=null)try{nsd.stopServiceDiscovery(d);}catch(RuntimeException ignored){}
 }
 private void stopLanAd(){
  android.net.nsd.NsdManager.RegistrationListener r=lanRegistration;lanRegistration=null;
  if(r!=null&&nsd!=null)try{nsd.unregisterService(r);}catch(RuntimeException ignored){}
 }
 private void publishLan(){localEvent("lan-rooms",new org.json.JSONArray(lanFound.values()).toString());}
 private void scanLan(){
  stopLanScan();stopLocal();nsd=(android.net.nsd.NsdManager)getSystemService(NSD_SERVICE);
  if(nsd==null){localEvent("lan-error","Yerel keşif desteklenmiyor");return;}
  int epoch=lanScanEpoch;
  lanDiscovery=new android.net.nsd.NsdManager.DiscoveryListener(){
   public void onDiscoveryStarted(String t){runOnUiThread(()->{if(epoch==lanScanEpoch)localEvent("lan-scan","started");});}
   public void onDiscoveryStopped(String t){}
   public void onStartDiscoveryFailed(String t,int e){runOnUiThread(()->{if(epoch==lanScanEpoch){stopLanScan();localEvent("lan-error","Yerel keşif başlatılamadı");}});}
   public void onStopDiscoveryFailed(String t,int e){}
   public void onServiceFound(android.net.nsd.NsdServiceInfo info){runOnUiThread(()->{if(epoch!=lanScanEpoch)return;String n=info.getServiceName();if(n!=null&&n.matches("ZINKLAN-[A-HJ-NP-Z2-9]{9}")&&lanFound.size()<32){try{LanCode code=LanCode.parse(n.substring(8));if(code.address.isSiteLocalAddress()){lanFound.put(n,code.value);publishLan();}}catch(Exception ignored){}}});}
   public void onServiceLost(android.net.nsd.NsdServiceInfo info){runOnUiThread(()->{if(epoch==lanScanEpoch){lanFound.remove(info.getServiceName());publishLan();}});}
  };
  try{nsd.discoverServices(LAN_TYPE,android.net.nsd.NsdManager.PROTOCOL_DNS_SD,lanDiscovery);localHandler.postDelayed(()->{if(epoch==lanScanEpoch){stopLanScan();localEvent("lan-scan-ended","");}},90000);}
  catch(RuntimeException e){stopLanScan();localEvent("lan-error","Yerel keşif başlatılamadı");}
 }
 private void advertiseLan(LanRoom room){
  stopLanAd();nsd=(android.net.nsd.NsdManager)getSystemService(NSD_SERVICE);if(nsd==null)return;
  android.net.nsd.NsdServiceInfo info=new android.net.nsd.NsdServiceInfo();info.setServiceName("ZINKLAN-"+room.code());info.setServiceType(LAN_TYPE);info.setPort(room.port());
  lanRegistration=new android.net.nsd.NsdManager.RegistrationListener(){
   public void onServiceRegistered(android.net.nsd.NsdServiceInfo i){runOnUiThread(()->{if(lanRegistration!=this){try{nsd.unregisterService(this);}catch(RuntimeException ignored){}return;}if(!info.getServiceName().equals(i.getServiceName()))stopLanAd();else localEvent("lan-advertise","started");});}
   public void onServiceUnregistered(android.net.nsd.NsdServiceInfo i){}
   public void onRegistrationFailed(android.net.nsd.NsdServiceInfo i,int e){runOnUiThread(()->{if(lanRegistration==this)stopLanAd();});}
   public void onUnregistrationFailed(android.net.nsd.NsdServiceInfo i,int e){}
  };
  try{nsd.registerService(info,android.net.nsd.NsdManager.PROTOCOL_DNS_SD,lanRegistration);}catch(RuntimeException ignored){stopLanAd();}
 }
 private void shareLan(){
  LanRoom room=lanRoom;if(room==null)return;
  android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(android.content.Intent.EXTRA_TEXT,room.url()+"\nAPK: zinkduel://lan?code="+room.code());startActivity(android.content.Intent.createChooser(i,"Yerel oda adresi"));
 }

 private android.app.AlertDialog lanQrDialog;
 private void dismissLanQr(){
  android.app.AlertDialog dialog=lanQrDialog;lanQrDialog=null;
  if(dialog!=null&&dialog.isShowing())dialog.dismiss();
 }
 private void showLanQr(){
  LanRoom room=lanRoom;if(room==null||!room.canInvite())return;
  dismissLanQr();
  try{
   com.google.zxing.common.BitMatrix matrix=LanInviteQr.encode(room.url());
   int size=matrix.getWidth();int[] pixels=new int[size*size];
   for(int y=0;y<size;y++)for(int x=0;x<size;x++)pixels[y*size+x]=matrix.get(x,y)?android.graphics.Color.BLACK:android.graphics.Color.WHITE;
   android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(pixels,size,size,android.graphics.Bitmap.Config.ARGB_8888);
   android.widget.ImageView image=new android.widget.ImageView(this);
   image.setImageBitmap(bitmap);image.setContentDescription("Yerel oda bağlantısı QR kodu");image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);image.setBackgroundColor(android.graphics.Color.WHITE);
   float density=getResources().getDisplayMetrics().density;
   int dp=Math.max(124,Math.min(232,getResources().getConfiguration().screenHeightDp-152));
   int side=Math.round(dp*density),padding=Math.round(16*density);
   android.widget.LinearLayout content=new android.widget.LinearLayout(this);
   content.setOrientation(android.widget.LinearLayout.HORIZONTAL);content.setGravity(android.view.Gravity.CENTER_VERTICAL);content.setPadding(padding,padding,padding,padding);
   content.addView(image,new android.widget.LinearLayout.LayoutParams(side,side));
   android.widget.TextView label=new android.widget.TextView(this);label.setPadding(padding,0,0,0);label.setText("Aynı Wi-Fi / hotspot ağına bağlan.\n\nArkadaşın iPhone kamerası veya Android QR okuyucusu ile kodu taratsın. Açılan sayfadan yerel odaya katılsın.\n\nGeçerli daveti açan ilk oyuncu otomatik katılır.\n\n"+room.url());
   label.setTextSize(14);content.addView(label,new android.widget.LinearLayout.LayoutParams(0,-2,1f));
   android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("İNTERNETSİZ ODA DAVETİ").setView(content).setPositiveButton("KAPAT",null).create();
   dialog.setOnDismissListener(v->{if(lanQrDialog==dialog)lanQrDialog=null;});lanQrDialog=dialog;dialog.show();
  }catch(Exception e){localEvent("lan-qr-error","QR gösterilemedi · Yerel adresi kopyala");}
 }
 private volatile LanRoom lanRoom;
 private volatile LanGuest lanGuest;
 private int lanEpoch=0;
 private boolean lanStarting=false;
 private void stopLan(){dismissLanQr();stopLanAd();lanEpoch++;lanStarting=false;LanRoom old=lanRoom;lanRoom=null;LanGuest guest=lanGuest;lanGuest=null;if(old!=null)old.close();if(guest!=null)guest.close();if(old!=null||guest!=null)getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
 private void startLanGuest(LanCode code){
  stopLanScan();stopLan();int epoch=lanEpoch;
  LanGuest g=new LanGuest(code,(kind,value)->runOnUiThread(()->{if(lanEpoch==epoch&&localOrigin()){localEvent(kind,value);if(kind.equals("lan-close")||kind.equals("lan-error"))MainActivity.this.stopLan();}}));
  lanGuest=g;getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  // Opt out of adaptive frame-rate power balancing where the platform exposes it.
  try {android.view.Window.class.getMethod("setFrameRatePowerSavingsBalanced",boolean.class).invoke(getWindow(),false);}catch(ReflectiveOperationException | RuntimeException ignored){}
g.start();
 }
 private void publishLanInvite(){
  LanRoom room=lanRoom;
  if(room!=null&&room.canInvite()&&localOrigin()){
   localEvent("lan-url",room.url());localEvent("lan-code",room.code());
  }
 }
 private void startLan(){
  if(lanStarting||lanRoom!=null){publishLanInvite();return;}
  stopLanScan();stopLan();int epoch=lanEpoch;lanStarting=true;
  new Thread(()->{
   LanRoom created=null;
   try(java.io.InputStream in=getAssets().open("offline/index.html");java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()){
    byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;)bytes.write(buf,0,n);
    created=new LanRoom(bytes.toByteArray(),(kind,value)->runOnUiThread(()->{
     if(lanEpoch!=epoch||!localOrigin())return;
     if(kind.equals("lan-request")||kind.equals("lan-open")||kind.equals("lan-close")||kind.equals("lan-error"))dismissLanQr();
     if(kind.equals("lan-open")||kind.equals("lan-close")||kind.equals("lan-error"))stopLanAd();
     localEvent(kind,value);
     if(kind.equals("lan-close")||kind.equals("lan-error"))stopLan();
    }));
    LanRoom room=created;
    runOnUiThread(()->{
     if(lanEpoch!=epoch||!localOrigin()){room.close();return;}
     lanStarting=false;lanRoom=room;
     try{
      getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      room.start();publishLanInvite();advertiseLan(room);
     }catch(RuntimeException e){stopLan();localEvent("lan-error","Yerel oda başlatılamadı");}
    });
   }catch(Exception e){
    if(created!=null)created.close();
    runOnUiThread(()->{if(lanEpoch==epoch&&localOrigin()){stopLan();localEvent("lan-error","Wi-Fi/hotspot IPv4 adresi veya boş LAN portu bulunamadı");}});
   }
  },"zink-lan-host").start();
 }
private boolean nativeTestOpen=false;
public final class LocalBridge {
  @JavascriptInterface public boolean announceHeadshot(float volume){if(!nativeMatchAuthorized||!headshotTtsReady)return false;runOnUiThread(()->{if(headshotTts!=null&&nativeMatchAuthorized){Bundle args=new Bundle();args.putFloat(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_VOLUME,Math.max(0f,Math.min(1f,volume)));headshotTts.speak("BOOM! HEADSHOT!",android.speech.tts.TextToSpeech.QUEUE_FLUSH,args,"zink-headshot");}});return true;}

  @JavascriptInterface public int nativeMatchVersion(){return 1;}
  @JavascriptInterface public int startNativeMatch(int session,boolean vsync,int width,int height){
   if(!nativeMatchAuthorized)return 0;
   if(session<=0||failedNativeSession==session)return -1;
   NativeMatchView v=nativeMatch;
   if(v!=null&&v.session==session&&requestedNativeSession==session)return v.status();
   if(requestedNativeSession!=session){requestedNativeSession=session;runOnUiThread(()->createNativeMatch(session,vsync,width,height));}
   return 0;
  }
  @JavascriptInterface public boolean nativeMatchMesh(int session,int slot,int revision,int total,int offset,String encoded){
   NativeMatchView v=nativeMatch;return nativeMatchAuthorized&&v!=null&&v.session==session&&requestedNativeSession==session&&v.upload(slot,revision,total,offset,encoded);
  }
  @JavascriptInterface public boolean nativeMatchFrame(int session,String data){
   NativeMatchView v=nativeMatch;return nativeMatchAuthorized&&v!=null&&v.session==session&&requestedNativeSession==session&&v.frame(data);
  }
  @JavascriptInterface public void nativeMatchResolution(int session,int width,int height){runOnUiThread(()->{NativeMatchView v=nativeMatch;if(nativeMatchAuthorized&&v!=null&&v.session==session&&requestedNativeSession==session)v.resizeSurface(width,height);});}
  @JavascriptInterface public int nativeMatchDrawCount(int session){NativeMatchView v=nativeMatch;return v!=null&&v.session==session?v.renderer.drawCount:0;}
  @JavascriptInterface public int nativeMatchSwapInterval(int session){NativeMatchView v=nativeMatch;return v!=null&&v.session==session?v.renderer.swapInterval:-1;}
  @JavascriptInterface public void stopNativeMatch(int session){if(requestedNativeSession==session){requestedNativeSession=0;runOnUiThread(()->{NativeMatchView v=nativeMatch;if(requestedNativeSession==0&&v!=null&&v.session==session)closeNativeMatch();});}}

  @JavascriptInterface public void openNativeGlesTest(){runOnUiThread(()->{if(!localOrigin()||nativeTestOpen||lanRoom!=null||lanGuest!=null)return;try{nativeTestOpen=true;startActivity(new android.content.Intent(MainActivity.this,NativeBenchmarkActivity.class));}catch(RuntimeException e){nativeTestOpen=false;localEvent("lan-error","Native GLES testi açılamadı");}});}

  @JavascriptInterface public void requestLanInvite(){runOnUiThread(()->{if(localOrigin())publishLanInvite();});}
  @JavascriptInterface public void scanLanRooms(){runOnUiThread(()->{if(localOrigin())scanLan();});}
  @JavascriptInterface public void stopLanScan(){runOnUiThread(()->{if(localOrigin())MainActivity.this.stopLanScan();});}
  @JavascriptInterface public void openLanGuest(String code){runOnUiThread(()->{if(localOrigin())requestDirectJoin(code,appVersion());});}
  @JavascriptInterface public void joinLan(String code,String version){runOnUiThread(()->{if(localOrigin())requestDirectJoin(code,version);});}
  @JavascriptInterface public void hostLanDirect(String version){runOnUiThread(()->{if(localOrigin())requestDirectHost(version);});}
  @JavascriptInterface public void showLanQr(){runOnUiThread(()->{if(localOrigin())MainActivity.this.showLanQr();});}
  @JavascriptInterface public void shareOnline(String code){runOnUiThread(()->{if(localOrigin()&&validOnlineInvite(code)){android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(android.content.Intent.EXTRA_TEXT,"https://"+HOST+"/invite?roomInvite="+code+"\nAPK: zinkduel://online?roomInvite="+code);startActivity(android.content.Intent.createChooser(i,"Maç daveti"));}});}
  @JavascriptInterface public void shareLan(){runOnUiThread(()->{if(localOrigin())MainActivity.this.shareLan();});}

  @JavascriptInterface public void hostLan(){runOnUiThread(()->{if(localOrigin())requestLanHost();});}
  @JavascriptInterface public void openOnline(){runOnUiThread(()->{if(localOrigin())MainActivity.this.openOnline();});}
  @JavascriptInterface public void sendLan(String data){if(data==null||data.length()>262144)return;LanRoom r=lanRoom;LanGuest g=lanGuest;if(r!=null)r.send(data);else if(g!=null)g.send(data);}
  @JavascriptInterface public void stopLan(){runOnUiThread(()->{if(localOrigin())MainActivity.this.stopLan();});}
  @JavascriptInterface public void copyLan(String value){if(value==null||value.length()>180)return;runOnUiThread(()->{if(localOrigin()){android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(c!=null)c.setPrimaryClip(android.content.ClipData.newPlainText("ZINK DUEL",value));}});}

  @JavascriptInterface public void scan(){runOnUiThread(()->{if(localOrigin())scanLocal();});}
  @JavascriptInterface public void advertise(String code){if(code!=null&&code.matches("[A-HJ-NP-Z2-9]{10}"))runOnUiThread(()->{if(localOrigin())advertiseLocal(code);});}
  @JavascriptInterface public void stop(){runOnUiThread(()->{if(localOrigin())stopLocal();});}
 }

 private static final String HOST="zink-duel.28berat28.workers.dev";
 private static boolean validOnlineInvite(String code){return code!=null&&code.matches("[A-Z0-9]{6,8}")&&!(code.length()==8&&code.startsWith("R"));}
 private String invitationAction(android.content.Intent intent){
  if(intent==null||!android.content.Intent.ACTION_VIEW.equals(intent.getAction()))return "";
  Uri u=intent.getData();if(u==null||!u.isHierarchical())return "";
  try{
   String scheme=u.getScheme(),host=u.getHost(),path=u.getPath();
   if("zinkduel".equals(scheme)&&"lan".equals(host)&&(path==null||path.isEmpty()||"/".equals(path))){
    LanCode c=LanCode.parse(u.getQueryParameter("code"));if(c.address.isSiteLocalAddress())return "lanJoin="+c.value;
   }
   if(("zinkduel".equals(scheme)&&"online".equals(host)&&(path==null||path.isEmpty()||"/".equals(path)))||(trustedUrl(u)&&"/invite".equals(path))){
    String c=u.getQueryParameter("roomInvite");if(validOnlineInvite(c))return "roomInvite="+c;
   }
  }catch(Exception ignored){}
  return "";
 }
 private void loadInvitation(String action){
  if(web==null||action.isEmpty())return;
  stopLanScan();stopLan();stopLocal();
  if(action.startsWith("lanJoin=")){openOfflineAction("&"+action);return;}
  offlineFallback=false;web.stopLoading();web.loadUrl("https://"+HOST+"/?app=1&"+action);
 }
 @Override protected void onNewIntent(android.content.Intent intent){super.onNewIntent(intent);setIntent(intent);loadInvitation(invitationAction(intent));}

 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  headshotTts=new android.speech.tts.TextToSpeech(this,status->{if(status==android.speech.tts.TextToSpeech.SUCCESS&&headshotTts!=null){headshotTtsReady=headshotTts.setLanguage(java.util.Locale.US)>=0;headshotTts.setPitch(.72f);headshotTts.setSpeechRate(.86f);}});
  getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  try {
   web=new WebView(this);
   // Keep normal hardware-accelerated WebView compositing; avoid a forced offscreen layer.
   web.setLayerType(View.LAYER_TYPE_NONE,null);
   web.setOverScrollMode(View.OVER_SCROLL_NEVER);
   web.setHorizontalScrollBarEnabled(false);
   web.setVerticalScrollBarEnabled(false);
   gameRoot=new android.widget.FrameLayout(this);web.setBackgroundColor(android.graphics.Color.TRANSPARENT);gameRoot.addView(web,new android.widget.FrameLayout.LayoutParams(-1,-1));setContentView(gameRoot);
   preferGameRefresh();
   WebSettings s=web.getSettings();
   s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
   s.setAllowFileAccess(false);s.setAllowContentAccess(false);
   s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
   web.setWebViewClient(new WebViewClient(){
    @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return "GET".equals(r.getMethod())?offlineAsset(r.getUrl()):null;}
    @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame()&&trustedUrl(r.getUrl())&&!OFFLINE_PATH.equals(r.getUrl().getPath()))openOffline();}
    @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e){if(r.isForMainFrame()&&trustedUrl(r.getUrl())&&!OFFLINE_PATH.equals(r.getUrl().getPath())&&e.getStatusCode()>=500)openOffline();}
    @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){nativeMatchAuthorized=false;closeNativeMatch();}
    @Override public void onPageFinished(WebView v,String url){nativeMatchAuthorized=trustedUrl(Uri.parse(url));if(trustedUrl(Uri.parse(url))&&!OFFLINE_PATH.equals(Uri.parse(url).getPath()))offlineFallback=false;if(trustedUrl(Uri.parse(url)))v.postDelayed(()->{preferGameRefresh();publishRefreshDiagnostics();},1000);}

    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){Uri u=r.getUrl();return !trustedUrl(u);}
    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){showError("WebView grafik işlemi kapandı. Uygulamayı yeniden açın.");return true;}
   });
   try{ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient(){
    @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest r){return "GET".equals(r.getMethod())?offlineAsset(r.getUrl()):null;}
   });}catch(RuntimeException ignored){}
   web.setWebChromeClient(new WebChromeClient());
   web.addJavascriptInterface(new LocalBridge(),"ZinkLocal");
   // Try the live game first; actual navigation failures trigger the offline fallback.
   String invite=invitationAction(getIntent());if(invite.isEmpty())web.loadUrl("https://"+HOST+"/?app=1");else loadInvitation(invite);
   web.post(()->applyImmersive());
  } catch(RuntimeException | LinkageError e){android.util.Log.e("ZinkDuel","Startup failure",e);showError("Açılış hatası: "+e.getClass().getSimpleName()+"\n"+String.valueOf(e.getMessage()));}
 }
 private void showError(String message){nativeMatchAuthorized=false;closeNativeMatch();stopLanScan();stopLan();stopLocal();WebView old=web;web=null;TextView t=new TextView(this);t.setText(message);t.setTextSize(18);t.setPadding(32,32,32,32);setContentView(t);if(old!=null)try{old.destroy();}catch(RuntimeException ignored){}}
 private void preferGameRefresh(){
   GameRefreshPolicy.apply(this);
   if(android.os.Build.VERSION.SDK_INT>=33){try{android.app.GameManager gm=getSystemService(android.app.GameManager.class);if(gm!=null)gm.setGameState(new android.app.GameState(false,android.app.GameState.MODE_GAMEPLAY_UNINTERRUPTIBLE));}catch(RuntimeException | LinkageError ignored){}}

   // Request the highest supported display cadence, without a game-side FPS cap.
   if(android.os.Build.VERSION.SDK_INT>=35&&web!=null){try{web.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);getWindow().getDecorView().setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);}catch(RuntimeException | LinkageError ignored){}}
   try {
    android.view.Display display=android.os.Build.VERSION.SDK_INT>=30?getDisplay():getWindowManager().getDefaultDisplay();
    if(display!=null){android.view.Display.Mode current=display.getMode(),best=current;
     for(android.view.Display.Mode mode:display.getSupportedModes())if(mode.getPhysicalWidth()==current.getPhysicalWidth()&&mode.getPhysicalHeight()==current.getPhysicalHeight()&&mode.getRefreshRate()>best.getRefreshRate())best=mode;
     android.view.WindowManager.LayoutParams attrs=getWindow().getAttributes();if(attrs.preferredDisplayModeId!=best.getModeId()||attrs.preferredRefreshRate!=best.getRefreshRate()){attrs.preferredDisplayModeId=best.getModeId();attrs.preferredRefreshRate=best.getRefreshRate();getWindow().setAttributes(attrs); } if(android.os.Build.VERSION.SDK_INT>=35&&web!=null){web.setRequestedFrameRate(best.getRefreshRate());getWindow().getDecorView().setRequestedFrameRate(best.getRefreshRate());}
    }
   } catch(RuntimeException | LinkageError e){android.util.Log.w("ZinkDuel","Optional refresh preference",e);}
 }
 private void publishRefreshDiagnostics(){
 if(!localOrigin())return;
 try{
 android.view.Display d=android.os.Build.VERSION.SDK_INT>=30?getDisplay():getWindowManager().getDefaultDisplay();
 android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);
 org.json.JSONObject data=new org.json.JSONObject();
 data.put("displayHz",d==null?0:d.getRefreshRate());
 data.put("powerSave",pm!=null&&pm.isPowerSaveMode());
 data.put("sdk",android.os.Build.VERSION.SDK_INT);
 data.put("requestedHz",getWindow().getAttributes().preferredRefreshRate);
 web.evaluateJavascript("window.duelNativeRefresh="+data.toString(),null);
 }catch(Exception ignored){}
 }
 private void applyImmersive(){try{getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}catch(RuntimeException e){android.util.Log.w("ZinkDuel","Fullscreen",e);}}
 private void signal(String name){if(web!=null)try{web.evaluateJavascript("window.dispatchEvent(new Event('"+name+"'))",null);}catch(RuntimeException e){android.util.Log.w("ZinkDuel","Lifecycle",e);}}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused){applyImmersive();preferGameRefresh();}else signal("duel-native-input-cancel");}
 @Override public void onBackPressed(){
  if(web==null){super.onBackPressed();return;}
  web.evaluateJavascript("typeof window.duelNativeBack==='function' && window.duelNativeBack()",result->{if(!"true".equals(result))super.onBackPressed();});
 }
 @Override protected void onPause(){closeNativeMatch();stopLanScan();stopLocal();signal("duel-native-input-cancel");if(web!=null)web.onPause();super.onPause();}
 @Override protected void onResume(){super.onResume();nativeTestOpen=false;if(web!=null){web.onResume();preferGameRefresh();web.postDelayed(()->{if(web!=null&&hasWindowFocus())preferGameRefresh();},500);signal("duel-native-resume");}}
 @Override protected void onDestroy(){if(headshotTts!=null){headshotTts.stop();headshotTts.shutdown();headshotTts=null;}headshotTtsReady=false;nativeMatchAuthorized=false;closeNativeMatch();stopLanScan();stopLan();stopLocal();if(web!=null){web.destroy();web=null;}super.onDestroy();}
}

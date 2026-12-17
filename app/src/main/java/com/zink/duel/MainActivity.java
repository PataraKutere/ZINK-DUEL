package com.zink.duel;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.net.Uri;
import android.view.View;
import android.widget.TextView;
public class MainActivity extends Activity {
 private WebView web;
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
    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){Uri u=r.getUrl();return !"https".equals(u.getScheme())||!HOST.equals(u.getHost());}
    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){showError("WebView grafik işlemi kapandı. Uygulamayı yeniden açın.");return true;}
   });
   web.setWebChromeClient(new WebChromeClient());
   web.loadUrl("https://"+HOST+"/?app=1");
   web.post(()->applyImmersive());
  } catch(RuntimeException | LinkageError e){android.util.Log.e("ZinkDuel","Startup failure",e);showError("Açılış hatası: "+e.getClass().getSimpleName()+"\n"+String.valueOf(e.getMessage()));}
 }
 private void showError(String message){WebView old=web;web=null;TextView t=new TextView(this);t.setText(message);t.setTextSize(18);t.setPadding(32,32,32,32);setContentView(t);if(old!=null)try{old.destroy();}catch(RuntimeException ignored){}}
 private void applyImmersive(){try{getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}catch(RuntimeException e){android.util.Log.w("ZinkDuel","Fullscreen",e);}}
 private void signal(String name){if(web!=null)try{web.evaluateJavascript("window.dispatchEvent(new Event('"+name+"'))",null);}catch(RuntimeException e){android.util.Log.w("ZinkDuel","Lifecycle",e);}}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)applyImmersive();else signal("duel-native-input-cancel");}
 @Override protected void onPause(){signal("duel-native-input-cancel");if(web!=null)web.onPause();super.onPause();}
 @Override protected void onResume(){super.onResume();if(web!=null){web.onResume();signal("duel-native-resume");}}
 @Override protected void onDestroy(){if(web!=null){web.destroy();web=null;}super.onDestroy();}
}

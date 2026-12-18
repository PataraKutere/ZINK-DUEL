package com.zink.duel;
import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
public final class NativeBenchmarkActivity extends Activity {
 private NativeRenderView surface;
 private NativeFpsComparison comparison;
 private Button compareButton,exploreButton,loadButton,fireButton,vsyncButton;
 private String report;
 private final android.os.Handler events=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable abortComparison=()->finishComparison(null);
 private void setComparisonControls(boolean measuring){
  exploreButton.setEnabled(!measuring&&surface.canExploreRedline());
  loadButton.setEnabled(!measuring);fireButton.setEnabled(!measuring);if(vsyncButton!=null)vsyncButton.setEnabled(!measuring);
 }
 private void finishComparison(String result){
  events.removeCallbacks(abortComparison);
  if(comparison==null)return;
  comparison=null;report=result;surface.setComparisonActive(false);surface.setExploreRedline(false);
  setComparisonControls(false);exploreButton.setText("REDLINE");
  compareButton.setText(result==null?"FPS karşılaştır":"Sonucu kopyala");
 }
 private void compareOrCopy(){
  if(comparison!=null){finishComparison(null);return;}
  if(report!=null){
   android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   if(clipboard!=null){clipboard.setPrimaryClip(android.content.ClipData.newPlainText("ZINK FPS",report));android.widget.Toast.makeText(this,"FPS sonucu kopyalandı",android.widget.Toast.LENGTH_SHORT).show();}
   report=null;compareButton.setText("FPS karşılaştır");return;
  }
  comparison=new NativeFpsComparison();surface.setComparisonActive(true);setComparisonControls(true);
  loadButton.setText("Nesne: 35");surface.setObjectCount(35);surface.setExploreRedline(false);
  requestFastDisplay();compareButton.setText("Ölçülüyor · iptal et");
  events.postDelayed(abortComparison,25000);
 }

 private float requestedHz;
 private Display activeDisplay(){return android.os.Build.VERSION.SDK_INT>=30?getDisplay():getWindowManager().getDefaultDisplay();}
 private void applySurfaceRate(SurfaceHolder holder){
  if(android.os.Build.VERSION.SDK_INT<30||requestedHz<=0)return;
  Surface target=holder.getSurface();
  if(target!=null&&target.isValid())try{
   target.setFrameRate(requestedHz,Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
  }catch(IllegalArgumentException | IllegalStateException e){android.util.Log.w("ZinkNative","Surface refresh request unavailable",e);}
 }
 private void requestFastDisplay(){
  GameRefreshPolicy.apply(this);
  if(surface==null)return;
  Display display=activeDisplay();
  if(display==null)return;
  Display.Mode current=display.getMode(),best=current;
  for(Display.Mode m:display.getSupportedModes())
   if(m.getPhysicalWidth()==current.getPhysicalWidth()&&m.getPhysicalHeight()==current.getPhysicalHeight()&&m.getRefreshRate()>best.getRefreshRate())best=m;
  requestedHz=best.getRefreshRate();
  WindowManager.LayoutParams p=getWindow().getAttributes();
  if(p.preferredDisplayModeId!=best.getModeId()||p.preferredRefreshRate!=requestedHz){
   p.preferredDisplayModeId=best.getModeId();p.preferredRefreshRate=requestedHz;getWindow().setAttributes(p);
  }
  if(android.os.Build.VERSION.SDK_INT>=35)surface.setRequestedFrameRate(requestedHz);
  applySurfaceRate(surface.getHolder());
 }
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
  FrameLayout root=new FrameLayout(this);root.setMotionEventSplittingEnabled(true);
  android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
  if(am==null||am.getDeviceConfigurationInfo().reqGlEsVersion<0x30000){new android.app.AlertDialog.Builder(this).setMessage("Native test OpenGL ES 3.0 gerektirir.").setPositiveButton("Kapat",(d,w)->finish()).setOnCancelListener(d->finish()).show();return;}
  TextView fps=new TextView(this);
  fps.setTextColor(0xffffffff);fps.setTextSize(15);fps.setPadding(16,10,16,10);
  fps.setText("Native GLES 3 • measuring");
  fps.setBackgroundColor(0x99000000);
  surface=new NativeRenderView(this,sample->{
   Display display=activeDisplay();
   boolean map=surface!=null&&surface.isExploringRedline();
   String stats=String.format(java.util.Locale.US,
       "%s • %.1f FPS\nEkran %.0f Hz / istek %.0f Hz\nP95 %.1f ms • >34 ms: %d/%d",
       map?"REDLINE":"FPS testi",sample.fps,display==null?0:display.getRefreshRate(),requestedHz,sample.p95Ms,sample.slow,sample.frames);
   if(!map&&surface!=null)stats+="\nHP "+surface.getTargetHp()+" | İsabet "+surface.getHitCount()+" | Eleme "+surface.getKillCount();
   if(comparison!=null){
    NativeFpsComparison.Step step=comparison.accept(map,sample,display==null?0:display.getRefreshRate(),requestedHz);
    if(step==NativeFpsComparison.Step.SWITCH_TO_REDLINE)surface.setExploreRedline(true);
    if(step==NativeFpsComparison.Step.COMPLETE){
     String result=comparison.summary();
     finishComparison(result);
     new android.app.AlertDialog.Builder(this).setTitle("Native FPS karşılaştırması")
         .setMessage(result).setPositiveButton("Kapat",null).show();
    }else stats+="\nÖlçüm: "+comparison.progress();
   }
   stats+="\nVSync isteği: "+(surface.isVsyncRequested()?"Açık":"Kapalı")+" | EGL: "+(surface.getAppliedSwapInterval()<0?"Doğrulanmadı":"kabul edildi")+" | FPS sınırı: yok";
   fps.setText(stats);
  });
  surface.getHolder().addCallback(new SurfaceHolder.Callback(){
   @Override public void surfaceCreated(SurfaceHolder holder){applySurfaceRate(holder);}
   @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){applySurfaceRate(holder);}
   @Override public void surfaceDestroyed(SurfaceHolder holder){}
  });
  root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
  View cross=new View(this){private final android.graphics.Paint paint=new android.graphics.Paint(3);@Override protected void onDraw(android.graphics.Canvas c){super.onDraw(c);paint.setColor(0xffe6ffff);paint.setStrokeWidth(2f*getResources().getDisplayMetrics().density);float x=getWidth()/2f,y=getHeight()/2f;float d=getResources().getDisplayMetrics().density;float arm=15*d,gap=5*d;c.drawLine(x-arm,y,x-gap,y,paint);c.drawLine(x+gap,y,x+arm,y,paint);c.drawLine(x,y-arm,x,y-gap,paint);c.drawLine(x,y+gap,x,y+arm,paint);}};
  int crossSize=Math.round(48*getResources().getDisplayMetrics().density);root.addView(cross,new FrameLayout.LayoutParams(crossSize,crossSize,Gravity.CENTER));
  Button fire=new Button(this);fireButton=fire;fire.setText("ATEŞ");fire.setOnClickListener(v->surface.fire());fire.setOnTouchListener((v,e)->{int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){surface.fire();v.setPressed(true);return true;}if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){v.setPressed(false);return true;}return true;});FrameLayout.LayoutParams fireParams=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.CENTER_VERTICAL);fireParams.rightMargin=24;root.addView(fire,fireParams);
  root.addView(fps,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT));
  setContentView(root);
  requestFastDisplay();
  Button exit=new Button(this);exit.setText("Oyuna dön");exit.setOnClickListener(v->finish());root.addView(exit,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT));
  LinearLayout movement=new LinearLayout(this);movement.setMotionEventSplittingEnabled(true);
  View joystick=new View(this){
   private final android.graphics.Paint p=new android.graphics.Paint(3);
   private float dx,dy;private int pointer=-1;
   @Override protected void onDraw(android.graphics.Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*.8f;p.setColor(0x557fffff);c.drawCircle(x,y,r,p);p.setColor(0xaaeeeeee);c.drawCircle(x+dx*r,y+dy*r,r*.35f,p);}
   @Override public boolean onTouchEvent(MotionEvent e){int a=e.getActionMasked();if(a==MotionEvent.ACTION_DOWN)pointer=e.getPointerId(0);if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP||(a==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.getActionIndex())==pointer)){pointer=-1;dx=dy=0;surface.setMovement(0,0);invalidate();return true;}int i=e.findPointerIndex(pointer);if(i>=0){float r=Math.max(1,Math.min(getWidth(),getHeight())*.4f);dx=(e.getX(i)-getWidth()/2f)/r;dy=(e.getY(i)-getHeight()/2f)/r;float n=Math.max(1f,(float)Math.hypot(dx,dy));dx/=n;dy/=n;surface.setMovement(-dy,dx);invalidate();}return true;}
  };
  int joystickSize=(int)(120*getResources().getDisplayMetrics().density);movement.addView(joystick,new LinearLayout.LayoutParams(joystickSize,joystickSize));
  Button reset=new Button(this);reset.setText("Sıfırla");reset.setOnClickListener(v->surface.resetCamera());movement.addView(reset);
  root.addView(movement,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.LEFT));
  Button load=new Button(this);loadButton=load;load.setText("35 / 350 / 700");final int[] levels={35,350,700};final int[] selected={0};load.setOnClickListener(v->{selected[0]=(selected[0]+1)%levels.length;surface.setObjectCount(levels[selected[0]]);load.setText("Nesne: "+levels[selected[0]]);});root.addView(load,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT));
  Button explore=new Button(this);exploreButton=explore;explore.setText("REDLINE");
  explore.setEnabled(surface.canExploreRedline());
  explore.setOnClickListener(v->{
   boolean redline=!surface.isExploringRedline();surface.setExploreRedline(redline);
   fire.setEnabled(!redline);load.setEnabled(!redline);
   explore.setText(redline?"FPS testine dön":"REDLINE");
  });
  FrameLayout.LayoutParams exploreParams=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.BOTTOM);
  exploreParams.bottomMargin=Math.round(56*getResources().getDisplayMetrics().density);
  root.addView(explore,exploreParams);
  compareButton=new Button(this);compareButton.setText("FPS karşılaştır");
  compareButton.setEnabled(surface.canExploreRedline());
  compareButton.setOnClickListener(v->compareOrCopy());
  FrameLayout.LayoutParams compareParams=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.BOTTOM);
  compareParams.bottomMargin=Math.round(108*getResources().getDisplayMetrics().density);
  root.addView(compareButton,compareParams);
  vsyncButton=new Button(this);boolean savedVsync=getPreferences(MODE_PRIVATE).getBoolean("vsync",false);surface.setVsync(savedVsync);vsyncButton.setText(savedVsync?"VSync: Açık":"VSync: Kapalı");vsyncButton.setOnClickListener(v->{boolean enabled=!surface.isVsyncRequested();surface.setVsync(enabled);getPreferences(MODE_PRIVATE).edit().putBoolean("vsync",enabled).apply();vsyncButton.setText(enabled?"VSync: Açık":"VSync: Kapalı");});FrameLayout.LayoutParams syncParams=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);root.addView(vsyncButton,syncParams);
  
 }
 @Override protected void onResume(){super.onResume();if(surface!=null){surface.onResume();requestFastDisplay();}}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)requestFastDisplay();else if(surface!=null)surface.setMovement(0,0);}
 @Override protected void onPause(){finishComparison(null);if(surface!=null)surface.onPause();super.onPause();}
}

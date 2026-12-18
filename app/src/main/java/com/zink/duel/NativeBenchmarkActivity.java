package com.zink.duel;
import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
public final class NativeBenchmarkActivity extends Activity {
 private NativeRenderView surface;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
  FrameLayout root=new FrameLayout(this);
  android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
  if(am==null||am.getDeviceConfigurationInfo().reqGlEsVersion<0x30000){new android.app.AlertDialog.Builder(this).setMessage("Native test OpenGL ES 3.0 gerektirir.").setPositiveButton("Kapat",(d,w)->finish()).setOnCancelListener(d->finish()).show();return;}
  TextView fps=new TextView(this);
  fps.setTextColor(0xffffffff);fps.setTextSize(20);fps.setPadding(24,16,24,16);
  fps.setText("Native GLES 3 • measuring");
  fps.setBackgroundColor(0x99000000);
  surface=new NativeRenderView(this,value->fps.setText(String.format(java.util.Locale.US,"Native GLES 3 • %.1f FPS | Display %.1f Hz | %.2f ms | HP %d | Hits %d | Kills %d",value,getWindowManager().getDefaultDisplay().getRefreshRate(),1000f/Math.max(value,0.01f),surface.getTargetHp(),surface.getHitCount(),surface.getKillCount())));
  root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
  View cross=new View(this){private final android.graphics.Paint paint=new android.graphics.Paint(3);@Override protected void onDraw(android.graphics.Canvas c){super.onDraw(c);paint.setColor(0xffe6ffff);paint.setStrokeWidth(2f*getResources().getDisplayMetrics().density);float x=getWidth()/2f,y=getHeight()/2f; c.drawLine(x-15,y,x-5,y,paint);c.drawLine(x+5,y,x+15,y,paint);c.drawLine(x,y-15,x,y-5,paint);c.drawLine(x,y+5,x,y+15,paint);}};
  root.addView(cross,new FrameLayout.LayoutParams(48,48,Gravity.CENTER));
  Button fire=new Button(this);fire.setText("ATEŞ");fire.setOnClickListener(v->surface.fire());FrameLayout.LayoutParams fireParams=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.CENTER_VERTICAL);fireParams.rightMargin=24;root.addView(fire,fireParams);
  root.addView(fps,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT));
  setContentView(root);
  if(android.os.Build.VERSION.SDK_INT>=35){surface.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);root.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);}
  Button exit=new Button(this);exit.setText("Oyuna dön");exit.setOnClickListener(v->{startActivity(new android.content.Intent(this,MainActivity.class));finish();});root.addView(exit,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT));
  LinearLayout movement=new LinearLayout(this);
  String[] labels={"←","↑","↓","→"};float[][] steps={{0,-.25f},{.25f,0},{-.25f,0},{0,.25f}};
  for(int i=0;i<labels.length;i++){final int index=i;Button b=new Button(this);b.setText(labels[i]);b.setOnTouchListener((v,event)->{int action=event.getActionMasked();if(action==MotionEvent.ACTION_DOWN){surface.setMovement(steps[index][0]*4,steps[index][1]*4);return true;}if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){surface.setMovement(0,0);if(action==MotionEvent.ACTION_UP)v.performClick();return true;}return true;});movement.addView(b);}
  Button reset=new Button(this);reset.setText("Sıfırla");reset.setOnClickListener(v->surface.resetCamera());movement.addView(reset);
  root.addView(movement,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.LEFT));
  Button load=new Button(this);load.setText("35 / 350 / 700");final int[] levels={35,350,700};final int[] selected={0};load.setOnClickListener(v->{selected[0]=(selected[0]+1)%levels.length;surface.setObjectCount(levels[selected[0]]);load.setText("Nesne: "+levels[selected[0]]);});root.addView(load,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT));
  Display display=getWindowManager().getDefaultDisplay();
  Display.Mode current=display.getMode(),best=current;
  for(Display.Mode m:display.getSupportedModes())if(m.getPhysicalWidth()==current.getPhysicalWidth()&&m.getPhysicalHeight()==current.getPhysicalHeight()&&m.getRefreshRate()>best.getRefreshRate())best=m;
  WindowManager.LayoutParams p=getWindow().getAttributes();p.preferredDisplayModeId=best.getModeId();p.preferredRefreshRate=best.getRefreshRate();getWindow().setAttributes(p);
  if(android.os.Build.VERSION.SDK_INT>=35){surface.setRequestedFrameRate(best.getRefreshRate());root.setRequestedFrameRate(best.getRefreshRate());}
 }
 @Override protected void onResume(){super.onResume();if(surface!=null)surface.onResume();}
 @Override protected void onPause(){if(surface!=null)surface.onPause();super.onPause();}
}

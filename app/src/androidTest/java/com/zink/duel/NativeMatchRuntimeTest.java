package com.zink.duel;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.test.InstrumentationTestCase;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.util.Base64;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Real Android surface composition, GLES draw and transparent HUD test. */
public final class NativeMatchRuntimeTest extends InstrumentationTestCase {
    public void testNativeSurfaceUnderTransparentHud() throws Exception {
        Instrumentation ins=getInstrumentation();
        Intent intent=new Intent(ins.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity=(MainActivity)ins.startActivitySync(intent);
        final NativeMatchView[] view=new NativeMatchView[1];
        final WebView[] hud=new WebView[1];
        CountDownLatch page=new CountDownLatch(1);
        try {
            ins.runOnMainSync(()->{
                FrameLayout root=new FrameLayout(activity);
                view[0]=new NativeMatchView(activity,101,false);
                root.addView(view[0],new FrameLayout.LayoutParams(-1,-1));
                hud[0]=new WebView(activity);
                hud[0].setBackgroundColor(Color.TRANSPARENT);
                hud[0].setWebViewClient(new WebViewClient(){@Override public void onPageFinished(WebView w,String url){page.countDown();}});
                root.addView(hud[0],new FrameLayout.LayoutParams(-1,-1));
                activity.setContentView(root);
                hud[0].loadDataWithBaseURL(null,"<html><body style='margin:0;background:transparent'><div style='position:absolute;left:0;top:0;width:30%;height:30%;background:#ff0000'></div></body></html>","text/html","UTF-8",null);
            });
            assertTrue("HUD never loaded",page.await(10,TimeUnit.SECONDS));
            ByteBuffer data=ByteBuffer.allocate(120).order(ByteOrder.LITTLE_ENDIAN);
            for(float[] p:new float[][]{{-1,2,-1},{1,2,-1},{0,2,1}})for(float v:new float[]{p[0],p[1],p[2],0,-1,0,0,1,0,10})data.putFloat(v);
            assertTrue(view[0].upload(0,1,120,0,Base64.encodeToString(data.array(),Base64.NO_WRAP)));
            assertTrue(view[0].upload(5,1,4,0,Base64.encodeToString(new byte[]{-1,-1,-1,-1},Base64.NO_WRAP)));
            String packet="{\"seq\":1,\"time\":0,\"tw\":1,\"th\":1,\"meshes\":[1,0,0,0,0,1],\"camera\":[0,0,0,1,0,0,0,1,0,0,0,1,1,1],\"light\":[0,0,1,1,1,1,0,0,0,0.5]}";
            assertTrue(view[0].frame(packet));
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
            while(view[0].renderer.lastDrawn==0&&!view[0].renderer.failed&&System.nanoTime()<end)Thread.sleep(80);
            assertFalse("Native GL shader/render failed",view[0].renderer.failed);
            assertEquals("No native frame drawn",1,view[0].renderer.lastDrawn);
            Thread.sleep(900);
            Bitmap img=ins.getUiAutomation().takeScreenshot();assertNotNull(img);
            int middle=img.getPixel(img.getWidth()/2,img.getHeight()/2);
            int red=img.getPixel(img.getWidth()/7,img.getHeight()/7);
            img.recycle();
            assertTrue("Native surface not visible through HUD: "+Integer.toHexString(middle),Color.green(middle)>180&&Color.red(middle)<80);
            assertTrue("HUD not composited above native surface: "+Integer.toHexString(red),Color.red(red)>180&&Color.green(red)<80);
        } finally {
            ins.runOnMainSync(()->{if(view[0]!=null)view[0].onPause();if(hud[0]!=null){if(hud[0].getParent() instanceof FrameLayout)((FrameLayout)hud[0].getParent()).removeView(hud[0]);hud[0].destroy();}activity.finish();});
        }
    }
}

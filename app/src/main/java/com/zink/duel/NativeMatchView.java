package com.zink.duel;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.util.Base64;

final class NativeMatchView extends GLSurfaceView {
    final int session;
    final NativeMatchPackets packets=new NativeMatchPackets();
    final NativeMatchRenderer renderer;
    NativeMatchView(Context c,int session,boolean vsync){
        super(c);this.session=session;
        setEGLContextClientVersion(3);setEGLConfigChooser(8,8,8,8,24,0);
        setPreserveEGLContextOnPause(false);
        renderer=new NativeMatchRenderer(c,vsync);
        setRenderer(renderer);
        // Every fresh match snapshot requests drawing immediately. No synthetic duplicated FPS.
        setRenderMode(RENDERMODE_WHEN_DIRTY);
        setClickable(false);setFocusable(false);
    }
    private int targetWidth,targetHeight;
    void resizeSurface(int w,int h){
        if(w<64||h<64||w>4096||h>4096)return;
        if(targetWidth>0&&Math.abs(w-targetWidth)<targetWidth*.10&&Math.abs(h-targetHeight)<targetHeight*.10)return;
        targetWidth=w;targetHeight=h;getHolder().setFixedSize(w,h);
    }
    boolean upload(int slot,int rev,int total,int offset,String encoded){
        if(encoded==null||encoded.length()>350000||renderer.failed)return false;
        try{return packets.upload(slot,rev,total,offset,Base64.decode(encoded,Base64.NO_WRAP));}
        catch(RuntimeException e){return false;}
    }
    boolean frame(String data){
        if(renderer.failed)return false;
        NativeMatchPackets.Frame f=packets.frame(data);if(f==null)return false;
        renderer.submit(f);requestRender();return true;
    }
    int status(){if(renderer.failed)return -1;return renderer.ready?Math.max(1,renderer.lastDrawn+1):0;}
    void setVsync(boolean value){renderer.vsync=value;requestRender();}
}

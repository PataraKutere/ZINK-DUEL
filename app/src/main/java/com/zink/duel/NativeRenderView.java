package com.zink.duel;

import android.content.Context;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Isolated native renderer prototype; not yet wired to gameplay. */
public final class NativeRenderView extends GLSurfaceView {
    public interface FrameListener { void onFps(float fps); }
    public NativeRenderView(Context context, FrameListener listener) {
        super(context);
        setEGLContextClientVersion(3);
        setEGLConfigChooser(8,8,8,8,24,0);
        setPreserveEGLContextOnPause(true);
        setRenderer(new Renderer() {
            private long start;
            private int frames;
            @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
                GLES30.glClearColor(.08f,.11f,.15f,1f);
                GLES30.glEnable(GLES30.GL_DEPTH_TEST);
                start=System.nanoTime();
                frames=0;
            }
            @Override public void onSurfaceChanged(GL10 gl,int width,int height) {
                GLES30.glViewport(0,0,width,height);
            }
            @Override public void onDrawFrame(GL10 gl) {
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
                frames++;
                long now=System.nanoTime();
                long elapsed=now-start;
                if(elapsed>=1000000000L) {
                    float fps=frames*1000000000f/elapsed;
                    frames=0;
                    start=now;
                    if(listener!=null) post(()->listener.onFps(fps));
                }
            }
        });
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }
}

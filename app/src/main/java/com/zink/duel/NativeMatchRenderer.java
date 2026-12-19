package com.zink.duel;

import android.content.Context;
import android.opengl.GLES30;
import android.opengl.EGL14;
import android.opengl.EGLDisplay;
import android.opengl.GLSurfaceView;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Draws the actual match geometry and viewmodel with the same shaders as the web renderer.
 * No gameplay state is simulated here: the shared authoritative client supplies each scene. */
final class NativeMatchRenderer implements GLSurfaceView.Renderer {
    private final Context context;
    private final AtomicReference<NativeMatchPackets.Frame> latest=new AtomicReference<>();
    private final int[] buffers=new int[5],vaos=new int[5],attrs=new int[4],counts=new int[5];
    private final NativeMatchPackets.Mesh[] uploaded=new NativeMatchPackets.Mesh[6];
    private int program,texture,width,height,requestedInterval=-1;
    private int lightWidth,lightHeight;
    private int uEye,uRight,uForward,uUp,uFocal,uScene,uModel,uOffset,uTime,uSun,uTint,uFog,uAmbient,uLight;
    volatile boolean ready,failed,vsync;
    volatile int lastDrawn,swapInterval=-1,drawCount;
    volatile long lastDrawNanos;
    // CPU submission duration, not GPU execution time. Split by submitted enemy geometry.
    volatile long enemyCpuNanos, noEnemyCpuNanos;
    volatile int frameDrawCalls, frameUploadBytes;
    private int currentDrawCalls,currentUploadBytes;
    private final int[] bufferCapacity=new int[5];
    private static final float[] IDENTITY={1,0,0,0,1,0,0,0,1},ZERO={0,0,0},GUNCAM={0,0,0,1,0,0,0,1,0,0,0,1,1,1};
    NativeMatchRenderer(Context context,boolean vsync){this.context=context.getApplicationContext();this.vsync=vsync;}
    void submit(NativeMatchPackets.Frame frame){latest.set(frame);}
    private String read(String name)throws Exception{
        try(InputStream in=context.getAssets().open("native/"+name)){java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] b=new byte[4096];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}
    }
    private int shader(int type,String code){
        int id=GLES30.glCreateShader(type);GLES30.glShaderSource(id,code);GLES30.glCompileShader(id);
        int[] ok=new int[1];GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0){String log=GLES30.glGetShaderInfoLog(id);GLES30.glDeleteShader(id);throw new IllegalStateException(log);}return id;
    }
    private int uniform(String name){return GLES30.glGetUniformLocation(program,name);}
    private void fail(Exception e){failed=true;ready=false;android.util.Log.e("ZinkNativeMatch","GLES match fallback",e);}
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        ready=false;lightWidth=0;lightHeight=0;lastDrawn=0;lastDrawNanos=0;requestedInterval=-1;swapInterval=-1;
        java.util.Arrays.fill(uploaded,null);java.util.Arrays.fill(counts,0);java.util.Arrays.fill(bufferCapacity,0);
        try{
            int vert=shader(GLES30.GL_VERTEX_SHADER,read("match.vert")),frag=shader(GLES30.GL_FRAGMENT_SHADER,read("match.frag"));
            program=GLES30.glCreateProgram();GLES30.glAttachShader(program,vert);GLES30.glAttachShader(program,frag);GLES30.glLinkProgram(program);
            GLES30.glDeleteShader(vert);GLES30.glDeleteShader(frag);
            int[] ok=new int[1];GLES30.glGetProgramiv(program,GLES30.GL_LINK_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES30.glGetProgramInfoLog(program));
            String[] names={"aPos","aNormal","aColor","aMat"};for(int i=0;i<4;i++){attrs[i]=GLES30.glGetAttribLocation(program,names[i]);if(attrs[i]<0)throw new IllegalStateException(names[i]);}
            uEye=uniform("uEye");uRight=uniform("uRight");uForward=uniform("uForward");uUp=uniform("uUp");uFocal=uniform("uFocal");uScene=uniform("uScene");uModel=uniform("uModel");uOffset=uniform("uOffset");uTime=uniform("uTime");uSun=uniform("uSun");uTint=uniform("uTint");uFog=uniform("uFog");uAmbient=uniform("uAmbient");uLight=uniform("uLight");
            GLES30.glGenBuffers(5,buffers,0);GLES30.glGenVertexArrays(5,vaos,0);for(int slot=0;slot<5;slot++){GLES30.glBindVertexArray(vaos[slot]);GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER,buffers[slot]);for(int i=0;i<4;i++){GLES30.glEnableVertexAttribArray(attrs[i]);GLES30.glVertexAttribPointer(attrs[i],i==3?1:3,GLES30.GL_FLOAT,false,40,i*12);}}GLES30.glBindVertexArray(0);int[] names2=new int[1];GLES30.glGenTextures(1,names2,0);texture=names2[0];
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE);GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glEnable(GLES30.GL_DEPTH_TEST);GLES30.glDepthFunc(GLES30.GL_LEQUAL);GLES30.glDisable(GLES30.GL_CULL_FACE);GLES30.glClearColor(.65f,.73f,.78f,1f);
            GLES30.glUseProgram(program);GLES30.glActiveTexture(GLES30.GL_TEXTURE0);GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture);GLES30.glUniform1i(uLight,0);
            check();ready=true;
        }catch(Exception e){fail(e);}
    }
    @Override public void onSurfaceChanged(GL10 unused,int w,int h){width=w;height=h;requestedInterval=-1;GLES30.glViewport(0,0,w,h);}
    private void check(){int err=GLES30.glGetError();if(err!=GLES30.GL_NO_ERROR)throw new IllegalStateException("GL error "+err);}
    private void interval(){int wanted=vsync?1:0;if(requestedInterval==wanted)return;requestedInterval=wanted;EGLDisplay display=EGL14.eglGetCurrentDisplay();swapInterval=display!=EGL14.EGL_NO_DISPLAY&&EGL14.eglSwapInterval(display,wanted)?wanted:-1;}
    private void cam(float[] a){GLES30.glUniform3fv(uEye,1,a,0);GLES30.glUniform3fv(uRight,1,a,3);GLES30.glUniform3fv(uForward,1,a,6);GLES30.glUniform3fv(uUp,1,a,9);GLES30.glUniform2fv(uFocal,1,a,12);}
    private void model(float[] m){GLES30.glUniformMatrix3fv(uModel,1,false,m==null?IDENTITY:m,0);GLES30.glUniform3fv(uOffset,1,m==null?ZERO:m,m==null?0:9);}
    private void draw(NativeMatchPackets.Frame f,int slot){
        NativeMatchPackets.Mesh mesh=f.meshes[slot];if(mesh==null)return;
        if(mesh.size==0)return;
        GLES30.glBindVertexArray(vaos[slot]);
        if(uploaded[slot]!=mesh){GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER,buffers[slot]);if(slot==0){GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,mesh.size,mesh.data.duplicate(),GLES30.GL_STATIC_DRAW);}else{int capacity=bufferCapacity[slot];if(capacity<mesh.size){capacity=Math.max(mesh.size,Math.max(4096,capacity*2));bufferCapacity[slot]=capacity;}GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,capacity,null,GLES30.GL_STREAM_DRAW);GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER,0,mesh.size,mesh.data.duplicate());}uploaded[slot]=mesh;counts[slot]=mesh.size/40;currentUploadBytes+=mesh.size;}
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES,0,counts[slot]);currentDrawCalls++;
    }
    @Override public void onDrawFrame(GL10 unused){
        if(!ready||failed||width<1||height<1)return;
        try{
            interval();NativeMatchPackets.Frame f=latest.get();if(f==null)return;
            long cpuStart=System.nanoTime();currentDrawCalls=0;currentUploadBytes=0;
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT|GLES30.GL_DEPTH_BUFFER_BIT);
            NativeMatchPackets.Mesh light=f.meshes[5];if(uploaded[5]!=light){if(lightWidth!=f.width||lightHeight!=f.height){GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_RGBA,f.width,f.height,0,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,light.data.duplicate());lightWidth=f.width;lightHeight=f.height;}else{GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D,0,0,0,f.width,f.height,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,light.data.duplicate());}uploaded[5]=light;}
            GLES30.glUniform1f(uTime,f.time);GLES30.glUniform3fv(uSun,1,f.light,0);GLES30.glUniform3fv(uTint,1,f.light,3);GLES30.glUniform3fv(uFog,1,f.light,6);GLES30.glUniform1f(uAmbient,f.light[9]);
            GLES30.glUniform1f(uScene,1);cam(f.camera);model(null);draw(f,0);if(f.enemy!=null){model(f.enemy);draw(f,1);model(null);}draw(f,2);draw(f,3);
            if(f.gun!=null){GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);GLES30.glUniform1f(uScene,0);cam(GUNCAM);GLES30.glUniform2fv(uFocal,1,f.gun,12);model(f.gun);draw(f,4);}
            check();if(lastDrawn!=f.seq)drawCount++;lastDrawn=f.seq;lastDrawNanos=System.nanoTime();frameDrawCalls=currentDrawCalls;frameUploadBytes=currentUploadBytes;
            if(f.enemy!=null)enemyCpuNanos=lastDrawNanos-cpuStart;else noEnemyCpuNanos=lastDrawNanos-cpuStart;
        }catch(Exception e){fail(e);}
    }
}

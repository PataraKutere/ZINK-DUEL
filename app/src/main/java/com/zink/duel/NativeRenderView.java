package com.zink.duel;

import android.content.Context;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Native GLES 3 training and benchmark, separate from the authoritative match engine. */
public final class NativeRenderView extends GLSurfaceView {
    private volatile float yaw=0f, pitch=0f;
    private volatile long aimSnapshot;
    private void publishAim(){aimSnapshot=((long)Float.floatToRawIntBits(yaw)<<32)|(Float.floatToRawIntBits(pitch)&0xffffffffL);}
    private float lastX,lastY;
    private final float lookSensitivity;
    private int lookPointer=-1;
    private volatile float cameraX=0f,cameraZ=2.4f;
    private volatile int objectCount=35;
    private final NativeRedline redline;
    private volatile boolean exploring, comparisonActive;
    private volatile boolean vsyncRequested=false;
    private volatile int appliedSwapInterval=-1;
    public boolean isVsyncRequested(){return vsyncRequested;}
    public int getAppliedSwapInterval(){return appliedSwapInterval;}
    public void setVsync(boolean enabled){vsyncRequested=enabled;metricsEpoch.incrementAndGet();}
    private void applySwapInterval(){
        final int desired=vsyncRequested?1:0;
        android.opengl.EGLDisplay display=android.opengl.EGL14.eglGetCurrentDisplay();
        appliedSwapInterval=display!=android.opengl.EGL14.EGL_NO_DISPLAY&&android.opengl.EGL14.eglSwapInterval(display,desired)?desired:-1;
    }
    private final java.util.concurrent.atomic.AtomicInteger metricsEpoch=new java.util.concurrent.atomic.AtomicInteger();
    private volatile long shotTime;
    private static final long FIRE_INTERVAL_NS=100_000_000L;
    private volatile int hitCount,killCount,targetHp=100;
    private final int[] targetHealth=new int[MAX_TARGETS];
    private final long[] respawnAt=new long[MAX_TARGETS];
    private static final long RESPAWN_NS=2_000_000_000L;
    private static final int MAX_TARGETS=3500;
    public int getKillCount(){return killCount;}
    public int getTargetHp(){return targetHp;}
    private volatile int lastHit=-1;
    private long lastHitAt;
    private static final long HIT_FLASH_NS=150_000_000L;
    public int getHitCount(){return hitCount;}
    public synchronized void fire(){if(exploring||comparisonActive)return;final long firedAt=System.nanoTime();if(shotTime!=0&&firedAt-shotTime<FIRE_INTERVAL_NS)return;final long aim=aimSnapshot;final float shotYaw=Float.intBitsToFloat((int)(aim>>>32)),shotPitch=Float.intBitsToFloat((int)aim);shotTime=firedAt;queueEvent(()->{
        double cp=Math.cos(shotPitch),dx=Math.sin(shotYaw)*cp,dy=-Math.sin(shotPitch),dz=-Math.cos(shotYaw)*cp;
        long now=System.nanoTime();double nearest=100;int hit=-1;double originX=cameraX,originZ=cameraZ;
        int count=objectCount;for(int i=0;i<count;i++){if(respawnAt[i]>now)continue;if(respawnAt[i]!=0){respawnAt[i]=0;targetHealth[i]=100;}double x=(i%7-3)*.85,z=-(i/7)*.9;
            double lo=0,hi=nearest;
            for(int axis=0;axis<3;axis++){double d=axis==0?dx:axis==1?dy:dz,o=(axis==0?originX:axis==1?0:originZ)-(axis==0?x:axis==1?-.3:z);if(Math.abs(d)<1e-8){if(Math.abs(o)>.35){hi=-1;break;}}else{double a=(-.35-o)/d,b=(.35-o)/d;lo=Math.max(lo,Math.min(a,b));hi=Math.min(hi,Math.max(a,b));}}
            if(hi>=lo&&hi>=0&&lo<nearest){nearest=lo;hit=i;}
        }
        if(hit>=0)lastHit=hit;if(hit>=0){lastHitAt=now;hitCount++;if(targetHealth[hit]==0)targetHealth[hit]=100;targetHealth[hit]=Math.max(0,targetHealth[hit]-25);targetHp=targetHealth[hit];if(targetHp==0){killCount++;respawnAt[hit]=now+RESPAWN_NS;}}
    });}
    private boolean blocked(float x,float z){if(exploring)return redline.blocked(x,z);if(x< -14.5f||x>14.5f||z< -24.5f||z>3.5f)return true;long now=System.nanoTime();int count=objectCount;int col=Math.round(x/.85f)+3,row=Math.round(-z/.9f);for(int rr=row-1;rr<=row+1;rr++)for(int cc=col-1;cc<=col+1;cc++){if(rr<0||cc<0||cc>=7||rr*7+cc>=count)continue;if(respawnAt[rr*7+cc]>now)continue;if(Math.abs(x-(cc-3)*.85f)<.55f&&Math.abs(z+rr*.9f)<.55f)return true;}return false;}
    private volatile long movementInput;
    public void setComparisonActive(boolean enabled){comparisonActive=enabled;movementInput=0;lookPointer=-1;}
    public void setMovement(float forward,float strafe){if(comparisonActive){movementInput=0;return;}float f=Float.isFinite(forward)?Math.max(-1f,Math.min(1f,forward)):0f;float st=Float.isFinite(strafe)?Math.max(-1f,Math.min(1f,strafe)):0f;movementInput=((long)Float.floatToRawIntBits(f)<<32)|(Float.floatToRawIntBits(st)&0xffffffffL);}
    @Override public void onPause(){setMovement(0,0);lookPointer=-1;super.onPause();}
    private void resetPosition(){
        cameraX=exploring?NativeRedline.SPAWN_X:0f;
        cameraZ=exploring?NativeRedline.SPAWN_Z:2.4f;
        yaw=exploring?NativeRedline.YAW:0f;pitch=0f;publishAim();
    }
    public void resetCamera(){setMovement(0,0);queueEvent(this::resetPosition);}
    public boolean canExploreRedline(){return redline!=null;}
    public boolean isExploringRedline(){return exploring;}
    public void setExploreRedline(boolean enabled){
        setMovement(0,0);
        queueEvent(()->{exploring=enabled&&redline!=null;resetPosition();metricsEpoch.incrementAndGet();});
    }
    @Override public void onResume(){metricsEpoch.incrementAndGet();super.onResume();}
    public void setObjectCount(int count){objectCount=Math.max(1,Math.min(MAX_TARGETS,count));metricsEpoch.incrementAndGet();}
    public void move(float forward,float strafe){queueEvent(()->{float a=yaw;float nx=cameraX+(float)(Math.sin(a)*forward+Math.cos(a)*strafe);float nz=cameraZ+(float)(-Math.cos(a)*forward+Math.sin(a)*strafe);if(!blocked(nx,cameraZ))cameraX=nx;if(!blocked(cameraX,nz))cameraZ=nz;});}
    @Override public boolean onTouchEvent(android.view.MotionEvent event){
        if(comparisonActive)return true;
        int action=event.getActionMasked();
        if(action==android.view.MotionEvent.ACTION_DOWN){lookPointer=event.getPointerId(0);lastX=event.getX();lastY=event.getY();return true;}
        if(action==android.view.MotionEvent.ACTION_MOVE){int i=event.findPointerIndex(lookPointer);if(i>=0){float x=event.getX(i),y=event.getY(i);yaw=(yaw+(x-lastX)*lookSensitivity)%(float)(2*Math.PI);pitch=Math.max(-1.4f,Math.min(1.4f,pitch+(y-lastY)*lookSensitivity));publishAim();lastX=x;lastY=y;}return true;}
        if(action==android.view.MotionEvent.ACTION_CANCEL||action==android.view.MotionEvent.ACTION_UP)lookPointer=-1;else if(action==android.view.MotionEvent.ACTION_POINTER_UP&&event.getPointerId(event.getActionIndex())==lookPointer){int next=event.getActionIndex()==0?1:0;if(next<event.getPointerCount()){lookPointer=event.getPointerId(next);lastX=event.getX(next);lastY=event.getY(next);}else lookPointer=-1;}
        return true;
    }
    private static int shader(int type,String source){
        int id=GLES30.glCreateShader(type);GLES30.glShaderSource(id,source);GLES30.glCompileShader(id);
        int[] status=new int[1];GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,status,0);
        if(status[0]==0){String log=GLES30.glGetShaderInfoLog(id);GLES30.glDeleteShader(id);throw new IllegalStateException(log);}
        return id;
    }
    public interface FrameListener { void onFrameStats(NativeFrameMeter.Sample sample); }
    public NativeRenderView(Context context, FrameListener listener) {
        super(context);
        NativeRedline loaded=null;
        try(java.io.Reader map=new java.io.InputStreamReader(context.getAssets().open("native/redline.grid"),java.nio.charset.StandardCharsets.UTF_8)){
            loaded=NativeRedline.read(map);
        }catch(java.io.IOException e){android.util.Log.w("ZinkNative","REDLINE unavailable",e);}
        redline=loaded;
        lookSensitivity=0.006f/Math.max(1f,getResources().getDisplayMetrics().density);
        setEGLContextClientVersion(3);
        setEGLConfigChooser(8,8,8,8,24,0);
        setPreserveEGLContextOnPause(true);
        setRenderer(new Renderer() {
            private long lastFrame;
            private int lastSwapRequest=-1;
            private final NativeFrameMeter frameMeter=new NativeFrameMeter();
            private int lastMetricsEpoch;
            private double bobPhase;
            private float bobAmount;
            private int modelVao,modelVbo,modelVertices,modelColorLocation;
            private float[] modelColor={.18f,.20f,.23f};
            private int program, vao, vbo, rotationLocation, aspectLocation,cameraLocation;
            private float aspect=1f;
            private int mapPassLocation,eyeLocation;
            private int[] mapVaos=new int[0],mapCounts=new int[0];
            private NativeRedline.Geometry[] mapGeometry;
            

            private int floorLocation;
            private int arenaLocation,weaponLocation,recoilLocation,hitLocation,offsetLocation,modelBobLocation;
            @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
                lastSwapRequest=-1;appliedSwapInterval=-1;
                GLES30.glClearColor(.08f,.11f,.15f,1f);
                GLES30.glEnable(GLES30.GL_DEPTH_TEST);
                program=GLES30.glCreateProgram();
                int vs=shader(GLES30.GL_VERTEX_SHADER,"#version 300 es\nprecision highp float; precision highp int; layout(location=0) in vec3 p; uniform vec4 cameraRotation; uniform float aspect; uniform vec2 cameraXZ; uniform int mapPass; uniform float mapEye; uniform int floorPass; uniform int arenaPass; uniform int instanceOffset; uniform int weaponPass; uniform float recoil; uniform vec2 modelBob;  out vec3 localPosition; flat out int instanceId; void main(){instanceId=gl_InstanceID+instanceOffset;localPosition=p;float c=cameraRotation.x,s=cameraRotation.y;vec3 world=mapPass==1?p:p+vec3(float(instanceId%7-3)*0.85,-0.3,-float(instanceId/7)*0.9);if(arenaPass==1){int id=gl_InstanceID;world=id<2?vec3(p.x*45.0,p.y*5.0+0.7,p.z*0.5+(id==0?4.0:-25.0)):vec3(p.x*0.5+(id==2?-15.0:15.0),p.y*5.0+0.7,p.z*42.0-10.5);localPosition=world;}if(floorPass==1){world=vec3(p.x*90.0,-0.85+p.y*0.2,p.z*90.0-15.0);localPosition=world;}if(mapPass==1){world=p;world.y-=mapEye;localPosition=p;}world.xz-=cameraXZ;vec3 q=vec3(c*world.x+s*world.z,world.y,-s*world.x+c*world.z);float cp=cameraRotation.z,sp=cameraRotation.w;q=vec3(q.x,cp*q.y-sp*q.z,sp*q.y+cp*q.z);if(weaponPass==1){q=vec3(p.x*0.22+0.24+modelBob.x,p.y*0.20-0.24+modelBob.y-recoil*0.18,p.z*0.8-0.75+recoil);localPosition=p;}float depth=-q.z;gl_Position=vec4(q.x*2.2/aspect,q.y*2.2,1.002002*depth-0.2002002,depth);}");
                int fs=shader(GLES30.GL_FRAGMENT_SHADER,"#version 300 es\nprecision highp float; precision highp int; in vec3 localPosition; flat in int instanceId; uniform int hitId; uniform int floorPass; uniform int weaponPass; uniform vec3 modelColor; uniform int mapPass; out vec4 color; void main(){vec3 n=normalize(cross(dFdx(localPosition),dFdy(localPosition)));float light=0.35+0.65*abs(dot(n,normalize(vec3(0.4,0.8,0.6))));vec3 base=vec3(0.25,0.75,0.85);if(floorPass==1){float tile=mod(floor(localPosition.x)+floor(localPosition.z),2.0);base=mix(vec3(0.20),vec3(0.27),tile);}if(floorPass==0&&weaponPass==0&&instanceId==hitId)base=vec3(0.9,0.3,0.12);if(weaponPass==1||mapPass==1)base=modelColor;color=vec4(base*light,1.0);}");
                GLES30.glAttachShader(program,vs);GLES30.glAttachShader(program,fs);GLES30.glLinkProgram(program);
                int[] status=new int[1];GLES30.glGetProgramiv(program,GLES30.GL_LINK_STATUS,status,0);if(status[0]==0){String log=GLES30.glGetProgramInfoLog(program);GLES30.glDeleteShader(vs);GLES30.glDeleteShader(fs);GLES30.glDeleteProgram(program);throw new IllegalStateException(log);}
                rotationLocation=GLES30.glGetUniformLocation(program,"cameraRotation");
                aspectLocation=GLES30.glGetUniformLocation(program,"aspect");cameraLocation=GLES30.glGetUniformLocation(program,"cameraXZ");floorLocation=GLES30.glGetUniformLocation(program,"floorPass");arenaLocation=GLES30.glGetUniformLocation(program,"arenaPass");weaponLocation=GLES30.glGetUniformLocation(program,"weaponPass");recoilLocation=GLES30.glGetUniformLocation(program,"recoil");hitLocation=GLES30.glGetUniformLocation(program,"hitId");offsetLocation=GLES30.glGetUniformLocation(program,"instanceOffset");
                
                GLES30.glDeleteShader(vs);GLES30.glDeleteShader(fs);
                modelColorLocation=GLES30.glGetUniformLocation(program,"modelColor");
                mapPassLocation=GLES30.glGetUniformLocation(program,"mapPass");
                eyeLocation=GLES30.glGetUniformLocation(program,"mapEye");
                modelBobLocation=GLES30.glGetUniformLocation(program,"modelBob");
                float[] vertices={
                  -.35f,-.35f,.35f,.35f,-.35f,.35f,.35f,.35f,.35f, -.35f,-.35f,.35f,.35f,.35f,.35f,-.35f,.35f,.35f,
                  -.35f,-.35f,-.35f,-.35f,.35f,-.35f,.35f,.35f,-.35f, -.35f,-.35f,-.35f,.35f,.35f,-.35f,.35f,-.35f,-.35f,
                  -.35f,-.35f,-.35f,-.35f,-.35f,.35f,-.35f,.35f,.35f, -.35f,-.35f,-.35f,-.35f,.35f,.35f,-.35f,.35f,-.35f,
                  .35f,-.35f,-.35f,.35f,.35f,-.35f,.35f,.35f,.35f, .35f,-.35f,-.35f,.35f,.35f,.35f,.35f,-.35f,.35f,
                  -.35f,.35f,-.35f,-.35f,.35f,.35f,.35f,.35f,.35f, -.35f,.35f,-.35f,.35f,.35f,.35f,.35f,.35f,-.35f,
                  -.35f,-.35f,-.35f,.35f,-.35f,-.35f,.35f,-.35f,.35f, -.35f,-.35f,-.35f,.35f,-.35f,.35f,-.35f,-.35f,.35f};
                java.nio.FloatBuffer data=java.nio.ByteBuffer.allocateDirect(vertices.length*4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();data.put(vertices).position(0);
                int[] ids=new int[1];GLES30.glGenVertexArrays(1,ids,0);vao=ids[0];GLES30.glBindVertexArray(vao);
                GLES30.glGenBuffers(1,ids,0);vbo=ids[0];GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER,vbo);GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,vertices.length*4,data,GLES30.GL_STATIC_DRAW);
                GLES30.glVertexAttribPointer(0,3,GLES30.GL_FLOAT,false,12,0);GLES30.glEnableVertexAttribArray(0);
                modelVertices=0;
                float[] mesh=null;
                modelColor=new float[]{.18f,.20f,.23f};
                try(java.io.InputStream in=context.getAssets().open("native/weapon.glb")){
                    NativeGlbMesh model=NativeGlbMesh.read(in);
                    mesh=model.positions;modelColor=model.color;
                }catch(java.io.IOException | IllegalArgumentException glbError){
                    android.util.Log.w("ZinkNative","GLB unavailable; trying OBJ",glbError);
                    try(java.io.InputStream in=context.getAssets().open("native/weapon.obj");
                        java.io.Reader reader=new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)){
                        mesh=NativeObjMesh.read(reader);
                    }catch(java.io.IOException | IllegalArgumentException objError){
                        android.util.Log.w("ZinkNative","Using fallback weapon geometry",objError);
                    }
                }
                if(mesh!=null){
                    java.nio.FloatBuffer mb=java.nio.ByteBuffer.allocateDirect(mesh.length*4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();mb.put(mesh).position(0);
                    GLES30.glGenVertexArrays(1,ids,0);modelVao=ids[0];GLES30.glBindVertexArray(modelVao);
                    GLES30.glGenBuffers(1,ids,0);modelVbo=ids[0];GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER,modelVbo);GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,mesh.length*4,mb,GLES30.GL_STATIC_DRAW);
                    GLES30.glVertexAttribPointer(0,3,GLES30.GL_FLOAT,false,12,0);GLES30.glEnableVertexAttribArray(0);modelVertices=mesh.length/3;
                }
                if(redline!=null){
                    mapGeometry=redline.geometry();
                    mapVaos=new int[mapGeometry.length];mapCounts=new int[mapGeometry.length];
                    GLES30.glGenVertexArrays(mapVaos.length,mapVaos,0);
                    int[] vbos=new int[mapVaos.length];GLES30.glGenBuffers(vbos.length,vbos,0);
                    for(int i=0;i<mapGeometry.length;i++){
                        float[] arr=mapGeometry[i].vertices;mapCounts[i]=arr.length/3;
                        if(arr.length==0)continue;
                        java.nio.FloatBuffer mb=java.nio.ByteBuffer.allocateDirect(arr.length*4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
                        mb.put(arr).position(0);
                        GLES30.glBindVertexArray(mapVaos[i]);GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER,vbos[i]);
                        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,arr.length*4,mb,GLES30.GL_STATIC_DRAW);
                        GLES30.glVertexAttribPointer(0,3,GLES30.GL_FLOAT,false,12,0);GLES30.glEnableVertexAttribArray(0);
                    }
                }
                lastFrame=0;
                frameMeter.reset();
                lastMetricsEpoch=metricsEpoch.get();
                bobPhase=0;bobAmount=0f;
            }
            @Override public void onSurfaceChanged(GL10 gl,int width,int height) {
                lastSwapRequest=-1;appliedSwapInterval=-1;
                GLES30.glViewport(0,0,width,height);
                aspect=Math.max(1,width)/(float)Math.max(1,height);
            }
            @Override public void onDrawFrame(GL10 gl) {
                int desired=vsyncRequested?1:0;
                if(lastSwapRequest!=desired){applySwapInterval();lastSwapRequest=desired;frameMeter.reset();lastFrame=0;}
                long tick=System.nanoTime();
                int epoch=metricsEpoch.get();
                if(epoch!=lastMetricsEpoch){lastMetricsEpoch=epoch;frameMeter.reset();lastFrame=0;}
                float dt=lastFrame==0?0f:Math.max(0f,Math.min(.15f,(tick-lastFrame)*1e-9f));lastFrame=tick;
                float previousX=cameraX,previousZ=cameraZ;
                long input=movementInput;float f=Float.intBitsToFloat((int)(input>>>32)),st=Float.intBitsToFloat((int)input);float magnitudeSquared=f*f+st*st;float norm=magnitudeSquared>1f?(float)Math.sqrt(magnitudeSquared):1f;long aim=aimSnapshot;float a=Float.intBitsToFloat((int)(aim>>>32)),framePitch=Float.intBitsToFloat((int)aim);
                float sin=(float)Math.sin(a),cos=(float)Math.cos(a);
                int substeps=Math.max(1,(int)Math.ceil(dt*120f));
                if(dt>0f&&(f!=0f||st!=0f))for(int sub=0;sub<substeps;sub++){float step=3f*dt/(norm*substeps);float nx=cameraX+(sin*f+cos*st)*step;float nz=cameraZ+(-cos*f+sin*st)*step;if(!blocked(nx,cameraZ))cameraX=nx;if(!blocked(cameraX,nz))cameraZ=nz;}
                float travel=(float)Math.hypot(cameraX-previousX,cameraZ-previousZ);
                bobPhase=(bobPhase+travel*6.3)%(2*Math.PI);
                float travelRatio=dt>0?Math.min(1f,travel/(3f*dt)):0f;
                bobAmount+=(travelRatio-bobAmount)*Math.min(1f,dt*12f);
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
                GLES30.glUseProgram(program);GLES30.glBindVertexArray(vao);
                // Camera coefficients are constant for this frame, not work for every vertex.
                GLES30.glUniform4f(rotationLocation,cos,sin,(float)Math.cos(framePitch),(float)Math.sin(framePitch));
                GLES30.glUniform1f(aspectLocation,aspect);
                GLES30.glUniform2f(cameraLocation,cameraX,cameraZ);
                GLES30.glUniform1i(mapPassLocation,0);
                if(exploring){
                    GLES30.glUniform1i(floorLocation,0);GLES30.glUniform1i(arenaLocation,0);
                    GLES30.glUniform1i(hitLocation,-1);GLES30.glUniform1i(weaponLocation,0);
                    GLES30.glUniform1i(mapPassLocation,1);
                    GLES30.glUniform1f(eyeLocation,NativeRedline.floor(cameraX,cameraZ)+NativeRedline.EYE);
                    for(int i=0;i<mapVaos.length;i++){
                        if(mapCounts[i]==0)continue;
                        GLES30.glBindVertexArray(mapVaos[i]);
                        GLES30.glUniform3fv(modelColorLocation,1,mapGeometry[i].color,0);
                        GLES30.glDrawArrays(GLES30.GL_TRIANGLES,0,mapCounts[i]);
                    }
                    GLES30.glUniform1i(mapPassLocation,0);GLES30.glBindVertexArray(vao);
                }else{
                GLES30.glUniform1i(offsetLocation,0);GLES30.glUniform1i(hitLocation,-1);GLES30.glUniform1i(weaponLocation,0);GLES30.glUniform1i(arenaLocation,0);GLES30.glUniform1i(floorLocation,1);GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES,0,36,1);
                GLES30.glUniform1i(floorLocation,0);GLES30.glUniform1i(arenaLocation,1);GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES,0,36,4);GLES30.glUniform1i(arenaLocation,0);GLES30.glUniform1i(hitLocation,tick-lastHitAt<HIT_FLASH_NS?lastHit:-1);int count=objectCount;int first=0;for(int i=0;i<=count;i++){if(i<count&&respawnAt[i]!=0&&respawnAt[i]<=tick){respawnAt[i]=0;targetHealth[i]=100;}if(i==count||respawnAt[i]>tick){if(i>first){GLES30.glUniform1i(offsetLocation,first);GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES,0,36,i-first);}first=i+1;}}GLES30.glUniform1i(offsetLocation,0);
                }
                GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);GLES30.glUniform1i(weaponLocation,1);GLES30.glUniform3fv(modelColorLocation,1,modelColor,0);GLES30.glUniform2f(modelBobLocation,(float)Math.sin(bobPhase)*.018f*bobAmount,(float)Math.cos(2*bobPhase)*.013f*bobAmount);
                GLES30.glUniform1f(recoilLocation,NativeFrameMeter.modelPulse(tick,shotTime));if(modelVertices>0)GLES30.glBindVertexArray(modelVao);GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES,0,modelVertices>0?modelVertices:36,1);
                NativeFrameMeter.Sample reading=frameMeter.record(tick);
                if(reading!=null && listener!=null && isAttachedToWindow())
                    post(()->{if(metricsEpoch.get()==epoch && isAttachedToWindow())listener.onFrameStats(reading);});
            }
        });
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }
}

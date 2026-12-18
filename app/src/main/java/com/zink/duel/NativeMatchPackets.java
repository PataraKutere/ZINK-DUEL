package com.zink.duel;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.json.JSONArray;
import org.json.JSONObject;

/** Validated immutable mesh snapshots. Rendering consumes only complete matching revisions. */
final class NativeMatchPackets {
    static final int SLOTS=6, ARENA=0, ENEMY=1, DECALS=2, FX=3, GUN=4, LIGHT=5;
    static final int MAX_CHUNK=262144;
    static final int[] LIMIT={24*1024*1024,4*1024*1024,4*1024*1024,4*1024*1024,4*1024*1024,1024*1024};
    static final class Mesh {
        final int revision, size;
        final ByteBuffer data;
        Mesh(int revision,ByteBuffer data) {this.revision=revision;this.data=data.asReadOnlyBuffer().order(ByteOrder.nativeOrder());size=data.capacity();}
    }
    private static final class Pending {
        final int revision,total;
        final ByteBuffer data;
        int written;
        Pending(int r,int n){revision=r;total=n;data=ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());}
    }
    private final Mesh[] meshes=new Mesh[SLOTS];
    private final Pending[] pending=new Pending[SLOTS];
    private int lastSequence;
    synchronized boolean upload(int slot,int revision,int total,int offset,byte[] chunk){
        if(slot<0||slot>=SLOTS||revision<=0||total<=0||total>LIMIT[slot]||
            total%(slot==LIGHT?4:120)!=0||chunk==null||chunk.length==0||chunk.length>MAX_CHUNK||
            offset<0||offset>total-chunk.length)return false;
        if(meshes[slot]!=null&&revision<=meshes[slot].revision)return false;
        Pending p=pending[slot];
        if(offset==0){if(p!=null&&revision<=p.revision)return false;p=new Pending(revision,total);pending[slot]=p;}
        if(p==null||p.revision!=revision||p.total!=total||p.written!=offset)return false;
        p.data.put(chunk);p.written+=chunk.length;
        if(p.written==total){p.data.flip();meshes[slot]=new Mesh(revision,p.data);pending[slot]=null;}
        return true;
    }
    static final class Frame {
        final int seq,width,height;
        final float time;
        final float[] camera,light,enemy,gun;
        final Mesh[] meshes;
        Frame(int seq,int width,int height,float time,float[] camera,float[] light,float[] enemy,float[] gun,Mesh[] meshes){
            this.seq=seq;this.width=width;this.height=height;this.time=time;this.camera=camera;this.light=light;this.enemy=enemy;this.gun=gun;this.meshes=meshes;
        }
    }
    private static float[] vector(JSONObject o,String key,int n)throws Exception{
        JSONArray a=o.getJSONArray(key);if(a.length()!=n)throw new IllegalArgumentException(key);
        float[] v=new float[n];for(int i=0;i<n;i++){double d=a.getDouble(i);if(!Double.isFinite(d)||Math.abs(d)>100000)throw new IllegalArgumentException(key);v[i]=(float)d;}return v;
    }
    synchronized Frame frame(String raw){
        if(raw==null||raw.length()>4096)return null;
        try{
            JSONObject o=new JSONObject(raw);int seq=o.getInt("seq"),width=o.getInt("tw"),height=o.getInt("th");
            if(seq<=lastSequence||width<1||height<1||width>512||height>512)return null;
            double time=o.getDouble("time");if(!Double.isFinite(time)||Math.abs(time)>1000)return null;
            float[] cam=vector(o,"camera",14),light=vector(o,"light",10);
            if(cam[12]<=0||cam[13]<=0||cam[12]>100||cam[13]>100)return null;
            JSONArray ids=o.getJSONArray("meshes");if(ids.length()!=SLOTS)return null;
            Mesh[] snap=new Mesh[SLOTS];
            for(int i=0;i<SLOTS;i++){int id=ids.getInt(i);if(id==0)continue;if(id<0||meshes[i]==null||meshes[i].revision!=id)return null;snap[i]=meshes[i];}
            if(snap[ARENA]==null||snap[LIGHT]==null||snap[LIGHT].size!=4*width*height)return null;
            float[] enemy=snap[ENEMY]!=null?vector(o,"enemy",12):null,gun=snap[GUN]!=null?vector(o,"gun",14):null;
            if(gun!=null&&(gun[12]<=0||gun[13]<=0||gun[12]>100||gun[13]>100))return null;
            lastSequence=seq;
            return new Frame(seq,width,height,(float)time,cam,light,enemy,gun,snap);
        }catch(Exception e){return null;}
    }
}

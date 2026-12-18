package com.zink.duel;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Static, embedded glTF 2.0 geometry for the native benchmark, not a full scene importer. */
final class NativeGlbMesh {
    private static final int JSON=0x4e4f534a, BIN=0x004e4942, LIMIT=4*1024*1024;
    final float[] positions;
    final float[] color;

    private NativeGlbMesh(float[] positions,float[] color) {
        this.positions=positions; this.color=color;
    }

    static NativeGlbMesh read(InputStream source) throws IOException {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] block=new byte[8192];
        for(int n;(n=source.read(block))!=-1;){
            if(n>LIMIT-data.size()) throw new IOException("GLB size limit");
            data.write(block,0,n);
        }
        ByteBuffer glb=ByteBuffer.wrap(data.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        require(glb.remaining()>=20 && glb.getInt()==0x46546c67 && glb.getInt()==2
                && glb.getInt()==glb.capacity(),"Invalid GLB header");
        ByteBuffer json=chunk(glb,JSON), bin=chunk(glb,BIN);
        require(!glb.hasRemaining(),"Unexpected GLB chunk");
        String raw=StandardCharsets.UTF_8.decode(json).toString();
        try {
            JSONObject doc=new JSONObject(raw);
            require(doc.getJSONObject("asset").getString("version").equals("2.0"),"Not glTF 2.0");
            require(doc.optJSONArray("extensionsRequired")==null || doc.getJSONArray("extensionsRequired").length()==0,
                    "Unsupported required extension");
            JSONArray buffers=doc.getJSONArray("buffers");
            require(buffers.length()==1,"Expected one embedded buffer");
            JSONObject buffer=buffers.getJSONObject(0);
            int size=buffer.getInt("byteLength");
            require(!buffer.has("uri") && size>=0 && size<=bin.capacity(),"Invalid embedded buffer");
            bin.limit(size);
            JSONArray meshes=doc.getJSONArray("meshes");
            require(meshes.length()==1,"Expected one mesh");
            JSONArray primitives=meshes.getJSONObject(0).getJSONArray("primitives");
            require(primitives.length()==1,"Expected one primitive");
            JSONObject primitive=primitives.getJSONObject(0);
            require(primitive.optInt("mode",4)==4,"Only triangles are supported");
            int position=primitive.getJSONObject("attributes").getInt("POSITION");
            View pos=new View(doc,bin,position,"VEC3",5126,12);
            require(pos.count<=100000,"Too many vertices");
            View indices=null;
            if(primitive.has("indices")){
                int index=primitive.getInt("indices");
                int format=doc.getJSONArray("accessors").getJSONObject(index).getInt("componentType");
                require(format==5121 || format==5123 || format==5125,"Invalid index type");
                indices=new View(doc,bin,index,"SCALAR",format,format==5121?1:format==5123?2:4);
            }
            int count=indices==null?pos.count:indices.count;
            require(count>0 && count<=300000 && count%3==0,"Invalid triangle count");
            float[] out=new float[count*3];
            for(int i=0;i<count;i++){
                long vertex=indices==null?i:indices.index(i);
                require(vertex<pos.count,"Index outside positions");
                for(int k=0;k<3;k++){
                    float v=bin.getFloat(pos.address((int)vertex)+k*4);
                    require(Float.isFinite(v),"Nonfinite position");
                    out[i*3+k]=v;
                }
            }
            float[] color={1,1,1};
            if(primitive.has("material")){
                JSONObject mat=doc.getJSONArray("materials").getJSONObject(primitive.getInt("material"));
                JSONObject pbr=mat.optJSONObject("pbrMetallicRoughness");
                JSONArray c=pbr==null?null:pbr.optJSONArray("baseColorFactor");
                if(c!=null)for(int i=0;i<3;i++){
                    double v=c.getDouble(i);
                    require(Double.isFinite(v)&&v>=0&&v<=1,"Invalid base color");
                    color[i]=(float)v;
                }
            }
            return new NativeGlbMesh(out,color);
        }catch(JSONException | IndexOutOfBoundsException e){
            throw new IOException("Invalid GLB metadata",e);
        }
    }

    private static ByteBuffer chunk(ByteBuffer buf,int type) throws IOException {
        require(buf.remaining()>=8,"Missing GLB chunk");
        int size=buf.getInt();
        require(buf.getInt()==type && size>=0 && (size&3)==0 && size<=buf.remaining(),"Invalid GLB chunk");
        ByteBuffer result=buf.slice().order(ByteOrder.LITTLE_ENDIAN);
        result.limit(size);
        buf.position(buf.position()+size);
        return result.slice().order(ByteOrder.LITTLE_ENDIAN);
    }

    private static void require(boolean ok,String message) throws IOException {
        if(!ok) throw new IOException(message);
    }

    private static final class View {
        final ByteBuffer bytes;
        final int count,start,stride,format;
        View(JSONObject doc,ByteBuffer bytes,int index,String shape,int format,int element) throws JSONException,IOException {
            this.bytes=bytes;this.format=format;
            JSONObject accessor=doc.getJSONArray("accessors").getJSONObject(index);
            require(accessor.getString("type").equals(shape) && accessor.getInt("componentType")==format
                    && !accessor.has("sparse") && !accessor.optBoolean("normalized",false),"Unsupported accessor");
            JSONObject view=doc.getJSONArray("bufferViews").getJSONObject(accessor.getInt("bufferView"));
            int base=view.optInt("byteOffset",0), length=view.getInt("byteLength");
            int offset=accessor.optInt("byteOffset",0);
            count=accessor.getInt("count");stride=view.optInt("byteStride",element);
            require(view.getInt("buffer")==0 && base>=0 && length>=0 && (long)base+length<=bytes.limit()
                    && offset>=0 && count>0 && stride>=element
                    && (long)offset+(long)(count-1)*stride+element<=length,"Accessor outside buffer");
            start=base+offset;
        }
        int address(int i){return start+i*stride;}
        long index(int i){
            int p=address(i);
            return format==5121?Byte.toUnsignedInt(bytes.get(p)):format==5123?Short.toUnsignedInt(bytes.getShort(p)):Integer.toUnsignedLong(bytes.getInt(p));
        }
    }
}

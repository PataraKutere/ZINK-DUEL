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
            double[] transform=staticTransform(doc);
            float[] out=new float[count*3];
            for(int i=0;i<count;i++){
                long vertex=indices==null?i:indices.index(i);
                require(vertex<pos.count,"Index outside positions");
                int p=pos.address((int)vertex);
                float x=bin.getFloat(p),y=bin.getFloat(p+4),z=bin.getFloat(p+8);
                require(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z),"Nonfinite position");
                for(int k=0;k<3;k++){
                    float v=(float)(transform[k]*x+transform[k+4]*y+transform[k+8]*z+transform[k+12]);
                    require(Float.isFinite(v),"Nonfinite transformed position");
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

    /** Bake the selected single static node into positions before sending geometry to GLES. */
    private static double[] staticTransform(JSONObject doc) throws JSONException,IOException {
        require(doc.optJSONArray("animations")==null || doc.getJSONArray("animations").length()==0,
                "Animated scenes are not supported by this loader");
        double[] identity={1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
        JSONArray nodes=doc.optJSONArray("nodes");
        if(nodes==null || nodes.length()==0) return identity;
        require(nodes.length()==1,"Expected one static node");
        JSONArray scenes=doc.optJSONArray("scenes");
        if(scenes!=null){
            JSONArray roots=scenes.getJSONObject(doc.optInt("scene",0)).getJSONArray("nodes");
            require(roots.length()==1 && roots.getInt(0)==0,"Unsupported scene roots");
        }
        JSONObject node=nodes.getJSONObject(0);
        require(node.getInt("mesh")==0 && !node.has("children") && !node.has("skin") && !node.has("weights"),
                "Unsupported node hierarchy or deforming mesh");
        if(node.has("matrix")){
            require(!node.has("translation") && !node.has("rotation") && !node.has("scale"),
                    "Cannot mix a matrix with translation, rotation or scale");
            double[] m=components(node,"matrix",identity);
            require(m[3]==0 && m[7]==0 && m[11]==0 && m[15]==1,"Invalid affine matrix");
            return m;
        }
        double[] t=components(node,"translation",new double[]{0,0,0});
        double[] s=components(node,"scale",new double[]{1,1,1});
        double[] q=components(node,"rotation",new double[]{0,0,0,1});
        double norm=Math.sqrt(q[0]*q[0]+q[1]*q[1]+q[2]*q[2]+q[3]*q[3]);
        require(Double.isFinite(norm) && norm>1e-8,"Invalid rotation");
        double x=q[0]/norm,y=q[1]/norm,z=q[2]/norm,w=q[3]/norm;
        return new double[]{
                (1-2*(y*y+z*z))*s[0],2*(x*y+z*w)*s[0],2*(x*z-y*w)*s[0],0,
                2*(x*y-z*w)*s[1],(1-2*(x*x+z*z))*s[1],2*(y*z+x*w)*s[1],0,
                2*(x*z+y*w)*s[2],2*(y*z-x*w)*s[2],(1-2*(x*x+y*y))*s[2],0,
                t[0],t[1],t[2],1};
    }

    private static double[] components(JSONObject node,String key,double[] fallback) throws JSONException,IOException {
        if(!node.has(key)) return fallback;
        JSONArray a=node.getJSONArray(key);
        require(a.length()==fallback.length,"Invalid transform length");
        double[] v=new double[fallback.length];
        for(int i=0;i<v.length;i++){
            v[i]=a.getDouble(i);
            require(Double.isFinite(v[i]) && Math.abs(v[i])<=1e6,"Invalid transform component");
        }
        return v;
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

package com.zink.duel;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class NativeGlbMeshTest {
    private byte[] asset() throws IOException {
        Path file=Path.of("src/main/assets/native/weapon.glb");
        if(!Files.exists(file))file=Path.of("app").resolve(file);
        return Files.readAllBytes(file);
    }

    private NativeGlbMesh read(byte[] bytes)throws IOException{
        return NativeGlbMesh.read(new ByteArrayInputStream(bytes));
    }
    private ByteBuffer little(byte[] array){
        return ByteBuffer.wrap(array).order(ByteOrder.LITTLE_ENDIAN);
    }
    private int bin(byte[] data){return 20+little(data).getInt(12)+8;}

    @Test public void loadsIndexedMeshAndMaterial() throws Exception {
        NativeGlbMesh mesh=read(asset());
        assertEquals(216*3,mesh.positions.length);
        assertArrayEquals(new float[]{.20f,.65f,.78f},mesh.color,.00001f);
        assertEquals(-.30f,mesh.positions[0],.00001f);
        assertEquals(.30f,mesh.positions[3],.00001f);
    }

    @Test(expected=IOException.class) public void rejectsTruncation() throws Exception {
        byte[] data=asset();read(Arrays.copyOf(data,data.length-4));
    }

    @Test(expected=IOException.class) public void rejectsBadVersion() throws Exception {
        byte[] data=asset();little(data).putInt(4,1);read(data);
    }

    @Test(expected=IOException.class) public void rejectsBadChunkType() throws Exception {
        byte[] data=asset();little(data).putInt(16,0);read(data);
    }

    @Test(expected=IOException.class) public void rejectsOutOfRangeIndex() throws Exception {
        byte[] data=asset();little(data).putShort(bin(data)+48*12,(short)-1);read(data);
    }

    @Test(expected=IOException.class) public void rejectsNonFinitePosition() throws Exception {
        byte[] data=asset();little(data).putFloat(bin(data),Float.NaN);read(data);
    }
    private byte[] withNode(String fields)throws Exception {
        byte[] file=asset();
        int bytes=little(file).getInt(12);
        String json=new String(file,20,bytes,java.nio.charset.StandardCharsets.UTF_8).trim();
        String changed=json.replace("\"nodes\":[{\"mesh\":0}]", "\"nodes\":[{\"mesh\":0,"+fields+"}]");
        assertNotEquals(json,changed);
        byte[] jsonBytes=changed.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int len=(jsonBytes.length+3)&~3;
        ByteBuffer newData=ByteBuffer.allocate(20+len+file.length-(20+bytes)).order(ByteOrder.LITTLE_ENDIAN);
        newData.putInt(0x46546c67).putInt(2).putInt(newData.capacity()).putInt(len).putInt(0x4e4f534a).put(jsonBytes);
        while(newData.position()<20+len)newData.put((byte)32);
        newData.put(file,20+bytes,file.length-(20+bytes));
        return newData.array();
    }

    @Test public void appliesNodeTranslationAndScale()throws Exception {
        float[] p=read(withNode("\"translation\":[1,0,0],\"scale\":[2,1,1]")).positions;
        assertEquals(.4f,p[0],.00001f);
        assertEquals(1.6f,p[3],.00001f);
    }

    @Test public void appliesQuaternionAndColumnMajorMatrix()throws Exception {
        float[] q=read(withNode("\"rotation\":[0,0,0.7071067811865476,0.7071067811865476]")).positions;
        assertEquals(.17f,q[0],.00001f);
        assertEquals(-.30f,q[1],.00001f);
        float[] m=read(withNode("\"matrix\":[1,0,0,0,0,1,0,0,0,0,1,0,3,2,1,1]")).positions;
        assertEquals(2.7f,m[0],.00001f);
        assertEquals(1.83f,m[1],.00001f);
    }

    @Test(expected=IOException.class) public void rejectsInvalidRotation()throws Exception {
        read(withNode("\"rotation\":[0,0,0,0]"));
    }
}

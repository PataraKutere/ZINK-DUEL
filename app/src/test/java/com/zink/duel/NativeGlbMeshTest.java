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
}

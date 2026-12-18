package com.zink.duel;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
public class NativeObjMeshTest {
 @Test public void quad()throws Exception{float[] mesh=NativeObjMesh.read(new StringReader("v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nf 1 2 3 4\n"));assertEquals(18,mesh.length);}
 @Test public void relative()throws Exception{assertEquals(9,NativeObjMesh.read(new StringReader("v 0 0 0\nv 1 0 0\nv 0 1 0\nf -3 -2 -1")).length);}
 @Test(expected=IOException.class) public void invalid()throws Exception{NativeObjMesh.read(new StringReader("v 0 0 0\nf 1 2 3"));}
}

package com.zink.duel;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;
import static org.junit.Assert.*;

public final class NativeRedlineTest {
    private String asset() throws IOException {
        Path file=Paths.get("src/main/assets/native/redline.grid");
        if(!Files.exists(file)) file=Path.of("app").resolve(file);
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
    @Test public void preservesAuthoredCoverAndStarts(){
        try{
            NativeRedline m=NativeRedline.read(new StringReader(asset()));
            assertEquals('r',m.tile(6,4));assertEquals('r',m.tile(18,12));
            assertEquals('c',m.tile(10,3));assertEquals('g',m.tile(12,8));
            assertFalse(m.blocked(NativeRedline.SPAWN_X,NativeRedline.SPAWN_Z));
            assertFalse(m.blocked(21.5f-12.5f,0));
        }catch(IOException e){throw new AssertionError(e);}
    }
    @Test public void collisionCatchesEdgesAndCover()throws Exception{
        NativeRedline m=NativeRedline.read(new StringReader(asset()));
        assertTrue(m.blocked(6.5f-12.5f,4.5f-8.5f));
        assertTrue(m.blocked(5.9f-12.5f,4.5f-8.5f));
        assertFalse(m.blocked(5.6f-12.5f,4.5f-8.5f));
        assertTrue(m.blocked(-60,0));assertTrue(m.blocked(Float.NaN,0));
    }
    @Test public void preservesRaisedSidePlatform(){
        assertEquals(0f,NativeRedline.floor(0,0),.0001f);
        assertEquals(.95f,NativeRedline.floor(0,-7),.0001f);
        assertEquals(.15f,NativeRedline.floor(0,-4.5f),.0001f);
    }
    @Test public void makesFiveNonemptyFiniteTriangleBatches()throws Exception{
        NativeRedline.Geometry[] batches=NativeRedline.read(new StringReader(asset())).geometry();
        assertEquals(5,batches.length);
        for(NativeRedline.Geometry g:batches){
            assertTrue(g.vertices.length>0);assertEquals(0,g.vertices.length%9);
            for(float v:g.vertices)assertTrue(Float.isFinite(v));
        }
    }
    @Test(expected=IOException.class) public void rejectsGapsInBoundary()throws Exception{
        NativeRedline.read(new StringReader("."+asset().substring(1)));
    }
}

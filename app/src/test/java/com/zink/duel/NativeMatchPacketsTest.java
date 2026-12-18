package com.zink.duel;
import org.junit.Test;
import static org.junit.Assert.*;
public class NativeMatchPacketsTest {
    private static String packet(int seq,int arena,int enemy,int gun){
        return "{\"seq\":"+seq+",\"time\":0,\"tw\":1,\"th\":1,\"meshes\":["+arena+","+enemy+",0,0,"+gun+",1],\"camera\":[0,0,0,1,0,0,0,1,0,0,0,1,1,1],\"light\":[0,0,1,1,1,1,0,0,0,0.5],\"enemy\":[1,0,0,0,1,0,0,0,1,0,0,0],\"gun\":[1,0,0,0,1,0,0,0,1,0,0,0,1,1]}";
    }
    private static NativeMatchPackets ready(){
        NativeMatchPackets p=new NativeMatchPackets();assertTrue(p.upload(0,1,120,0,new byte[120]));assertTrue(p.upload(5,1,4,0,new byte[4]));return p;
    }
    @Test public void completeFrameAndOptionalGun(){
        NativeMatchPackets p=ready();assertTrue(p.upload(4,2,120,0,new byte[120]));
        NativeMatchPackets.Frame a=p.frame(packet(1,1,0,2));assertNotNull(a);assertNotNull(a.gun);
        assertNull(p.frame(packet(1,1,0,2)));NativeMatchPackets.Frame b=p.frame(packet(2,1,0,0));assertNotNull(b);assertNull(b.gun);
    }
    @Test public void partialAndOutOfOrderNeverVisible(){
        NativeMatchPackets p=ready();assertTrue(p.upload(0,2,240,0,new byte[120]));
        assertNull(p.frame(packet(1,2,0,0)));assertFalse(p.upload(0,2,240,60,new byte[120]));
        assertTrue(p.upload(0,2,240,120,new byte[120]));assertNotNull(p.frame(packet(1,2,0,0)));
        assertFalse(p.upload(0,1,120,0,new byte[120]));assertNull(p.frame(packet(2,1,0,0)));
    }
    @Test public void rejectBoundsAndBadDimensions(){
        NativeMatchPackets p=ready();assertFalse(p.upload(-1,2,120,0,new byte[120]));
        assertFalse(p.upload(0,2,120,0,new byte[121]));assertFalse(p.upload(0,2,120000000,0,new byte[120]));
        assertFalse(p.upload(1,2,121,0,new byte[121]));assertNull(p.frame(packet(1,1,0,0).replace("\"tw\":1","\"tw\":2")));
        assertNull(p.frame(packet(1,1,0,0).replace("\"time\":0","\"time\":100000")));
    }
}

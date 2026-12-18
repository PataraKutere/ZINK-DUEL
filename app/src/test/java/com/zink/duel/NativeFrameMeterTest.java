package com.zink.duel;

import org.junit.Test;
import static org.junit.Assert.*;

public final class NativeFrameMeterTest {
    @Test public void reportsSteadyCadence(){
        NativeFrameMeter meter=new NativeFrameMeter();
        NativeFrameMeter.Sample sample=null;
        for(int i=0;i<=60;i++)sample=meter.record(1+i*16_666_667L);
        assertNotNull(sample);
        assertEquals(60f,sample.fps,.01f);
        assertEquals(16.667f,sample.p95Ms,.001f);
        assertEquals(0,sample.slow);
    }
    @Test public void showsSlowTail(){
        NativeFrameMeter meter=new NativeFrameMeter();
        long now=1L;meter.record(now);
        for(int i=0;i<60;i++)assertNull(meter.record(now+=15_000_000L));
        NativeFrameMeter.Sample sample=null;
        for(int i=0;i<3;i++)sample=meter.record(now+=35_000_000L);
        assertNotNull(sample);
        assertEquals(15f,sample.p95Ms,.001f);
        assertEquals(3,sample.slow);
        assertEquals(63,sample.frames);
    }
    @Test public void resetExcludesPausedGap(){
        NativeFrameMeter meter=new NativeFrameMeter();
        assertNull(meter.record(1));
        assertNull(meter.record(500_000_001L));
        meter.reset();
        assertNull(meter.record(20_000_000_001L));
        assertNull(meter.record(20_015_000_001L));
    }
    @Test public void cosmeticPulseRisesAndReturns(){
        long start=100_000_000L;
        assertEquals(0f,NativeFrameMeter.modelPulse(start,0),0f);
        assertEquals(0f,NativeFrameMeter.modelPulse(start-1,start),0f);
        assertEquals(.12f,NativeFrameMeter.modelPulse(start+18_000_000L,start),.0001f);
        assertTrue(NativeFrameMeter.modelPulse(start+55_000_000L,start)<.12f);
        assertEquals(0f,NativeFrameMeter.modelPulse(start+166_000_000L,start),0f);
    }
}

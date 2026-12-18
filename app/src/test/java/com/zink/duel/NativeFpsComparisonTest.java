package com.zink.duel;

import org.junit.Test;
import static org.junit.Assert.*;

public final class NativeFpsComparisonTest {
    private final NativeFrameMeter.Sample fast=new NativeFrameMeter.Sample(60,17,0,60);
    private final NativeFrameMeter.Sample slow=new NativeFrameMeter.Sample(30,35,8,30);

    @Test public void ignoresWrongSceneAndWarmup(){
        NativeFpsComparison n=new NativeFpsComparison();
        assertEquals(NativeFpsComparison.Step.WAIT,n.accept(true,slow,60,120));
        assertEquals(NativeFpsComparison.Step.WAIT,n.accept(false,slow,60,120));
        assertEquals(NativeFpsComparison.Step.WAIT,n.accept(false,fast,60,120));
        assertTrue(n.progress().contains("1/3"));
    }

    @Test public void summarizesRealSceneRatesIndependently(){
        NativeFpsComparison n=new NativeFpsComparison();
        for(int i=0;i<3;i++)assertEquals(NativeFpsComparison.Step.WAIT,n.accept(false,fast,59,120));
        assertEquals(NativeFpsComparison.Step.SWITCH_TO_REDLINE,n.accept(false,fast,60,120));
        assertTrue(n.redline());
        for(int i=0;i<3;i++)assertEquals(NativeFpsComparison.Step.WAIT,n.accept(true,slow,60,120));
        assertEquals(NativeFpsComparison.Step.COMPLETE,n.accept(true,slow,60,120));
        assertTrue(n.summary().contains("35 nesne: 60.0 FPS"));
        assertTrue(n.summary().contains("REDLINE: 30.0 FPS"));
        assertTrue(n.summary().contains("59–60 Hz"));
        assertTrue(n.summary().contains("24/90"));
    }

    @Test(expected=IllegalStateException.class) public void unfinishedComparisonCannotBeReported(){
        NativeFpsComparison n=new NativeFpsComparison();
        n.accept(false,fast,60,120);
        n.summary();
    }
}

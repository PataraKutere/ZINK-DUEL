package com.zink.duel;

import java.util.Locale;

/** Compares two equally sampled native scenes, rejecting stale scene callbacks. */
final class NativeFpsComparison {
    enum Step { WAIT, SWITCH_TO_REDLINE, COMPLETE }
    private final Scene[] scenes={new Scene(),new Scene()};
    private int index;
    private boolean warm=true;
    private static final int WINDOWS=3;

    Step accept(boolean redline,NativeFrameMeter.Sample sample,float hz,float requestedHz) {
        if(index>=scenes.length)return Step.COMPLETE;
        if(redline!=(index==1)||!Float.isFinite(sample.fps)||sample.fps<=0||sample.frames<=0)return Step.WAIT;
        if(warm){warm=false;return Step.WAIT;}
        Scene s=scenes[index];
        s.add(sample,hz,requestedHz);
        if(s.windows<WINDOWS)return Step.WAIT;
        warm=true;
        return ++index==1?Step.SWITCH_TO_REDLINE:Step.COMPLETE;
    }

    boolean redline(){return index==1;}
    String progress(){return (redline()?"REDLINE":"35 nesne")+" "+scenes[Math.min(index,1)].windows+"/"+WINDOWS;}
    String summary(){
        if(index!=scenes.length)throw new IllegalStateException("Measurement incomplete");
        return scenes[0].line("35 nesne")+"\n"+scenes[1].line("REDLINE");
    }

    private static final class Scene {
        int windows,frames,slow;
        float requestedHz,peakP95,minHz=Float.POSITIVE_INFINITY,maxHz;
        double elapsed;
        void add(NativeFrameMeter.Sample s,float hz,float request){
            windows++;frames+=s.frames;slow+=s.slow;
            elapsed+=s.frames/(double)s.fps;
            peakP95=Math.max(peakP95,s.p95Ms);
            if(hz>0&&Float.isFinite(hz)){minHz=Math.min(minHz,hz);maxHz=Math.max(maxHz,hz);}
            if(request>0&&Float.isFinite(request))requestedHz=Math.max(requestedHz,request);
        }
        String line(String name){
            String screen=Float.isFinite(minHz)?String.format(Locale.US,"%.0f–%.0f Hz",minHz,maxHz):"bilinmiyor";
            return String.format(Locale.US,"%s: %.1f FPS | ekran %s | istek %.0f Hz | en yüksek P95 %.1f ms | >34 ms %d/%d",
                    name,frames/elapsed,screen,requestedHz,peakP95,slow,frames);
        }
    }
}

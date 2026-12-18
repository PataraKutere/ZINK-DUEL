package com.zink.duel;

import java.util.Arrays;

/** Measures render callback cadence, not hardware present timing. GL-thread only. */
final class NativeFrameMeter {
    private static final long WINDOW_NS=1_000_000_000L;
    private static final long SLOW_NS=34_000_000L;
    private final long[] samples=new long[512];
    private long previous,elapsed;
    private int frames,slow;

    void reset(){previous=elapsed=0L;frames=slow=0;}

    Sample record(long now){
        if(previous==0 || now<=previous){previous=now;return null;}
        long delta=now-previous;
        previous=now;
        samples[frames%samples.length]=delta;
        frames++;
        if(delta>SLOW_NS)slow++;
        elapsed+=delta;
        if(elapsed<WINDOW_NS)return null;
        int count=Math.min(frames,samples.length);
        long[] sorted=Arrays.copyOf(samples,count);
        Arrays.sort(sorted);
        int p95=Math.max(0,(int)Math.ceil(count*.95)-1);
        Sample result=new Sample((float)(frames*1e9/elapsed),sorted[p95]/1e6f,slow,frames);
        elapsed=0;frames=slow=0;
        return result;
    }

    // Cosmetic displacement for the in-game model; never modifies camera or aim.
    static float modelPulse(long now,long trigger){
        if(trigger<=0 || now<trigger)return 0f;
        double millis=(now-trigger)*1e-6;
        if(millis>=165)return 0f;
        if(millis<18)return (float)(.12*millis/18);
        double remaining=1-(millis-18)/147;
        return (float)(.12*remaining*remaining);
    }

    static final class Sample {
        final float fps,p95Ms;
        final int slow,frames;
        Sample(float fps,float p95Ms,int slow,int frames){
            this.fps=fps;this.p95Ms=p95Ms;this.slow=slow;this.frames=frames;
        }
    }
}

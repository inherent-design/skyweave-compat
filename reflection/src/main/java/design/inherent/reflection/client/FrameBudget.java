package design.inherent.reflection.client;

/** One render-thread account, in nanoseconds. All optional views spend the same credit. */
public final class FrameBudget {
    private static final double MS=1_000_000;
    private double frame, jitter, cpu=3*MS, gpu, credit, spent, target;
    private int pressure, healthy, quality=2;
    private boolean used;

    public void begin(int fps) {
        target=1e9/Math.clamp(fps,10,240);
        double spare=target-frame-jitter-Math.min(2*MS,target*.12);
        // A small refill permits an occasional cheap refresh even under sustained load.
        credit=Math.min(40*MS,credit+Math.clamp(spare,target*.035,target*.45));
        used=false;
        spent=0;
    }

    public void finish(long duration) {
        double base=Math.clamp(duration-spent,0,250*MS);
        if(frame==0) frame=base;
        jitter+=(Math.abs(base-frame)-jitter)*.125;
        frame+=(base-frame)*.125;
        if(frame+jitter+cost()*.25>target) {
            healthy=0;
            if(++pressure>=8) { quality=Math.max(0,quality-1); pressure=0; }
        } else {
            pressure=0;
            if(++healthy>=60) { quality=Math.min(2,quality+1); healthy=0; }
        }
    }

    private double cost() { return Math.max(cpu,gpu); }
    public int quality() { return quality; }

    public boolean acquire() { return acquire(true); }

    boolean acquire(boolean backoff) {
        if(used || target<=0 || backoff && credit<Math.min(cost(),40*MS)) return false;
        used=true;
        return true;
    }

    public void charge(long nanos) {
        spent+=nanos;
        cpu+=(nanos-cpu)*.25;
        credit=Math.max(-40*MS,credit-Math.max(nanos,gpu));
    }

    public void gpuSample(long nanos) {
        if(nanos>0 && nanos<1_000_000_000L) gpu=gpu==0?nanos:gpu+(nanos-gpu)*.25;
    }

    long interval(boolean moving) {
        return interval(moving,30,true);
    }

    long interval(boolean moving,int rate,boolean backoff) {
        long minimum=Math.max(moving?0:125_000_000L,1_000_000_000L/rate);
        return backoff ? Math.max(minimum,MirrorView.intervalNanos((long)cost(),rate)) : minimum;
    }
}

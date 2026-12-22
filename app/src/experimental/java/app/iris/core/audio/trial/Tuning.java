package app.iris.core.audio.trial;

/** The target depends on recent timing and occupancy, never on duration. */
final class Tuning {
    private static final int STEP=2048;
    final Trial.Port io;
    final int capacity, floor;
    int size,peak,grows,shrinks,failures;
    boolean fixed;
    long quietSince;
    Tuning(Trial.Port p,int minimum)throws Exception{
        io=p;
        int actual=p.frames();
        Trial.require(actual>0 && actual<=Trial.MAX_FRAMES,"badBuffer");
        capacity=actual;size=actual;
        int preferred=Math.min(capacity,Math.max(Trial.BUFFER_FRAMES,(minimum+1)/2));
        if(preferred<size)apply(preferred);
        floor=size;peak=size;
    }
    private void apply(int ask)throws Exception{
        if(ask==size || fixed)return;
        int prior=size,rc=io.resize(ask);
        size=io.frames();
        Trial.require(size>0 && size<=capacity,"badResize");
        if(rc<0 || size==prior){failures++;fixed=true;}
        peak=Math.max(peak,size);
    }
    void adjust(long time,int gap,int ahead,boolean starved)throws Exception{
        if(fixed || capacity==floor)return;
        boolean pressure=starved || 3L*ahead<size || gap*48L*3>=2L*size;
        int prior=size;
        if(pressure){
            quietSince=time;
            apply(starved?capacity:Math.min(size+STEP,capacity));
            if(size>prior)grows++;
        }else if(2L*ahead<size || gap>100){
            quietSince=time;
        }else if(size>floor && time-quietSince>=8000){
            // Reducing the limit does not discard queued samples.
            apply(Math.max(floor,size-STEP));quietSince=time;
            if(size<prior)shrinks++;
        }
    }
    void summary(Trial t){
        t.put("capacityFrames",capacity);t.put("initialFrames",floor);t.put("peakFrames",peak);
        t.put("finalFrames",size);t.put("bufferGrows",grows);t.put("bufferShrinks",shrinks);
        t.put("resizeUnsupported",failures!=0);
    }
}

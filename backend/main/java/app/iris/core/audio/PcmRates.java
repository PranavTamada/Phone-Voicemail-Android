package app.iris.core.audio;

import android.media.*;

/** Android minima are candidates. The opened client and actual route still have to agree. */
public final class PcmRates {
    public static final int[] RATES={8000,16000,24000,32000,44100,48000};
    public static final long GREETING_SECONDS=Integer.MAX_VALUE/48000L-10;
    public static int min(int rate,boolean in,int encoding){
        try{return in?AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,encoding):
            AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,encoding);}
        catch(RuntimeException unavailable){return -1;}
    }
    public static int minimum(int rate,boolean input){return min(rate,input,AudioFormat.ENCODING_PCM_16BIT);}
    public static int[] candidates(boolean greeting){
        Runtime vm=Runtime.getRuntime();
        long headroom=vm.maxMemory()-vm.totalMemory()+vm.freeMemory();
        return greeting && headroom>8L*1024*1024?new int[]{24000,16000,32000,44100,48000,8000}:
            new int[]{16000,8000,24000,32000,44100,48000};
    }
    public static int select(boolean greeting){
        for(int rate:candidates(greeting)){
            int in=minimum(rate,true),out=minimum(rate,false);
            if(in>0 && in<=64000 && out>0 && out<=262144)return rate;
        }
        return 0;
    }
}

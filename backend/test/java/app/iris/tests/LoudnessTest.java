package app.iris.tests;

import app.iris.core.audio.Loudness;
import java.util.Arrays;
import java.util.Random;

/** Playback gain on synthetic sound. Says nothing about how a phone's earpiece sounds. */
public final class LoudnessTest {
    private static final int RATE=16000;
    private static int checks;
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);checks++;}
    private static byte[] bytes(double[] sound){
        byte[] out=new byte[sound.length*2];
        for(int i=0;i<sound.length;i++){int v=(int)Math.round(sound[i]);out[2*i]=(byte)v;out[2*i+1]=(byte)(v>>8);}
        return out;
    }
    private static int at(byte[] pcm,int i){return (pcm[2*i]&255)|(pcm[2*i+1]<<8);}
    private static double[] tone(double seconds,double level){
        double[] out=new double[(int)(seconds*RATE)];
        for(int i=0;i<out.length;i++)out[i]=level*Math.sin(2*Math.PI*440*i/RATE);
        return out;
    }
    private static Loudness measure(byte[] pcm)throws Exception{
        return Loudness.measure((offset,into,start,count)->{
            int n=(int)Math.min(count,pcm.length-offset);System.arraycopy(pcm,(int)offset,into,start,n);return n;
        },pcm.length/2,RATE);
    }
    private static byte[] play(byte[] saved,int buffer)throws Exception{
        Loudness loud=measure(saved);
        byte[] out=saved.clone();
        for(int from=0;from<saved.length;from+=buffer){
            byte[] part=Arrays.copyOfRange(saved,from,Math.min(saved.length,from+buffer));
            int next=from+part.length;
            byte[] ahead=Arrays.copyOfRange(saved,next,Math.min(saved.length,next+loud.step*2));
            loud.apply(part,part.length,ahead,ahead.length);
            System.arraycopy(part,0,out,from,part.length);
        }
        return out;
    }
    public static void main(String[] args)throws Exception{
        // A quiet recording comes up by one constant factor, so its shape is unchanged.
        byte[] quiet=bytes(tone(4,600)),copy=quiet.clone(),raised=play(quiet,8000);
        check(Arrays.equals(copy,quiet),"the source is not changed");
        float gain=measure(quiet).gain;
        check(gain>6 && gain<=8,"quiet gain "+gain);
        for(int i=0;i<quiet.length/2;i++)check(Math.abs(at(raised,i)-at(quiet,i)*gain)<=1,"shape at "+i);
        // A normal or loud one is left alone, to the bit.
        for(double level:new double[]{5000,12000,32767}){
            byte[] loud=bytes(tone(2,level));
            check(Arrays.equals(loud,play(loud,8000)),"loud "+level);
        }
        // Silence and line noise near zero are not raised.
        check(measure(new byte[RATE*4]).gain==1,"silence");
        check(measure(new byte[2]).gain==1,"one sample");
        // Quiet speech with sudden shouts and full-scale clicks never clips, whatever the buffer size.
        Random random=new Random(4);
        double[] mixed=new double[RATE*20];
        for(int i=0;i<mixed.length;i++){
            boolean shout=i%(RATE*5)>RATE*4 && i%(RATE*5)<RATE*4+2000;
            mixed[i]=Math.max(-32768,Math.min(32767,random.nextGaussian()*(shout?9000:i/3200%3==2?20:250)));
        }
        for(int i=7;i<mixed.length;i+=37111)mixed[i]=i%2==0?32767:-32768;
        byte[] saved=bytes(mixed);
        for(int buffer:new int[]{8000,2240,640,320}){
            byte[] heard=play(saved,buffer);
            double before=0,after=0,last=-1,jump=0;
            for(int i=0;i<mixed.length;i++){
                int a=at(saved,i),b=at(heard,i);
                check(Math.abs(b)<=29001,"clipped "+b+" at "+i);
                if(a!=0)check(b==0 || (a>0)==(b>0),"wrapped at "+i);
                if(Math.abs(a)>200){
                    double g=b/(double)a;
                    if(last>0)jump=Math.max(jump,Math.abs(g-last));
                    last=g;
                }else last=-1;
                if(i%(RATE*5)<RATE*3){before+=(double)a*a;after+=(double)b*b;}
            }
            check(after>before*9,"quiet parts are at least 9.5 dB louder with buffer "+buffer+", "+after/before);
            check(jump<.12,"gain moves smoothly, largest step "+jump);
        }
        // The measurement of a long recording reads a bounded part of it.
        long[] read={0};
        Loudness.measure((offset,into,start,count)->{Arrays.fill(into,start,start+count,(byte)1);read[0]+=count;return count;},3600L*48000,48000);
        check(read[0]<=48*32768,"one hour reads "+read[0]);
        System.out.println("Playback loudness checks passed: "+checks);
    }
}

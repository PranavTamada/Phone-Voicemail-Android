package app.iris;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.widget.*;
import java.nio.*;
import java.util.concurrent.*;

final class VoiceTrack extends SeekBar {
    final Path detail=new Path();
    private static final ExecutorService POOL=Executors.newSingleThreadExecutor();
    private static final android.util.LruCache<String,float[]> CACHE=new android.util.LruCache<>(60);
    private final Paint p=new Paint(3);
    boolean playing;
    private float[] levels;
    private float reveal=1f;
    private void showBars(){
        if(!base.fx.rich()||levels==null)return;
        base.fx.run(this,425,IrisMotion.OUT,t->{reveal=t;invalidate();},null);
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();showBars();}
    private final Base base;
    private Future<?> task;
    private static final int BARS=72;
    VoiceTrack(Main m,float[] bars){
        super(m);base=m;levels=bars;
        setEnabled(false);setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setMax(1000);playing=true;
    }
    VoiceTrack(Main m,String audio){
        super(m);base=m;setContentDescription("Seek voicemail");
        task=MailStore.IO.submit(()->{
            try{
                float[] bars=m.mail.vault.levels(audio,BARS);
                post(()->{levels=bars;showBars();invalidate();});
            }catch(Exception ignored){post(()->setContentDescription("Audio unavailable"));}
        });
    }
    VoiceTrack(Base m,Uri uri){
        super(m);base=m;setContentDescription("Seek voicemail");
        levels=CACHE.get(uri.toString());
        if(levels==null)task=POOL.submit(()->{
            float[] data=decode(m.getApplicationContext(),uri);
            if(data!=null&&!Thread.currentThread().isInterrupted()){
                CACHE.put(uri.toString(),data);post(()->{levels=data;showBars();invalidate();});
            }
        });
    }
    protected void onDetachedFromWindow(){if(task!=null)task.cancel(true);super.onDetachedFromWindow();}
    static float[] decode(Context c,Uri uri){
        MediaCodec codec=null;MediaExtractor ex=new MediaExtractor();
        try{
            ex.setDataSource(c,uri,null);
            MediaFormat fmt=null;
            for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat f=ex.getTrackFormat(i);
                if(f.getString(MediaFormat.KEY_MIME).startsWith("audio/")){fmt=f;ex.selectTrack(i);break;}
            }
            if(fmt==null||!fmt.containsKey(MediaFormat.KEY_DURATION))return null;
            long length=fmt.getLong(MediaFormat.KEY_DURATION);
            if(length<=0)return null;
            int rate=fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            String mime=fmt.getString(MediaFormat.KEY_MIME);
            float[] bars=new float[BARS];
            if("audio/raw".equals(mime)){
                if(fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)&&fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)!=2)return null;
                ByteBuffer raw=ByteBuffer.allocateDirect(262144).order(ByteOrder.LITTLE_ENDIAN);
                while(!Thread.currentThread().isInterrupted()){
                    raw.clear();int n=ex.readSampleData(raw,0);if(n<=0)break;
                    raw.position(0);raw.limit(n);scan(raw,ex.getSampleTime(),rate,channels,length,bars);
                    if(!ex.advance())break;
                }
            }else{
                codec=MediaCodec.createDecoderByType(mime);codec.configure(fmt,null,null,0);codec.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean eof=false;
                long timeout=android.os.SystemClock.elapsedRealtime()+12000;
                while(!Thread.currentThread().isInterrupted()){
                    if(android.os.SystemClock.elapsedRealtime()>timeout)return null;
                    if(!eof){
                        int id=codec.dequeueInputBuffer(4000);
                        if(id>=0){
                            ByteBuffer b=codec.getInputBuffer(id);int n=ex.readSampleData(b,0);eof=n<0;
                            codec.queueInputBuffer(id,0,Math.max(0,n),eof?0:ex.getSampleTime(),eof?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                            if(!eof)ex.advance();
                        }
                    }
                    int index=codec.dequeueOutputBuffer(info,5000);
                    if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                        MediaFormat out=codec.getOutputFormat();
                        if(out.containsKey(MediaFormat.KEY_PCM_ENCODING)&&out.getInteger(MediaFormat.KEY_PCM_ENCODING)!=2)return null;
                        rate=out.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=out.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }else if(index>=0){
                        if(info.size>0)timeout=android.os.SystemClock.elapsedRealtime()+12000;
                        if(info.size>0)scan(codec.getOutputBuffer(index).order(ByteOrder.LITTLE_ENDIAN),info.presentationTimeUs,rate,channels,length,bars);
                        codec.releaseOutputBuffer(index,false);
                        if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                    }
                }
            }
            float max=1;for(float v:bars)max=Math.max(max,v);
            for(int i=0;i<bars.length;i++)bars[i]=(float)Math.sqrt(bars[i]/max);
            return bars;
        }catch(Exception e){return null;}finally{ex.release();if(codec!=null)codec.release();}
    }
    static void scan(ByteBuffer b,long ts,int rate,int channels,long length,float[] bars){
        int start=b.position(),skip=Math.max(1,rate/8000)*2*channels;
        for(int j=start;j+1<b.limit();j+=skip){
            long t=ts+(j-start)*500000L/(rate*channels);
            int k=(int)Math.max(0,Math.min(BARS-1,t*BARS/length));
            bars[k]=Math.max(bars[k],Math.abs((int)b.getShort(j)));
        }
    }
    Shader energy;
    protected void onDraw(Canvas c){
        if(levels==null){super.onDraw(c);return;}
        float step=(getWidth()-getPaddingLeft()-getPaddingRight())/(BARS-1f),y=getHeight()/2f;
        if((playing||isPressed())&&step>0&&y>0&&base.fx.rich()){
            float progress=getProgress()/(float)Math.max(1,getMax());
            int k=(int)((BARS-1)*progress);
            if(energy==null)energy=new RadialGradient(0,0,1,base.ui.hue,0,Shader.TileMode.CLAMP);
            c.save();c.translate(getPaddingLeft()+progress*(BARS-1)*step,y);c.scale(2*y,2*y);
            p.setShader(energy);p.setAlpha((int)(levels[k]*127));c.drawRect(-1,-1,1,1,p);p.setShader(null);c.restore();
        }
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(step*.57f);
        for(int i=0;i<BARS;i++){
            float x=getPaddingLeft()+step*i,h=y*(.045f+.74f*levels[i])*Math.max(.06f,Math.min(1,(reveal*1.24f-i/(float)BARS)*5));
            if(isPressed()&&Math.abs(i-getProgress()*(BARS-1f)/getMax())<4)h=Math.min(y-1,h*1.23f);
            p.setColor(i*getMax()<=getProgress()*(BARS-1)?base.V:Aurora.alpha(base.INK,115));
            c.drawLine(x,y-h,x,y+h,p);
        }
        p.setColor(base.V);p.setStrokeWidth(4);float x=getPaddingLeft()+step*(BARS-1)*getProgress()/getMax();
        c.drawLine(x,3,x,getHeight()-3,p);
        if(isPressed()){
            p.setStyle(Paint.Style.FILL);p.setColor(Aurora.alpha(base.V,75));float r=base.dp(12);Facet.paint(c,detail,x-r,y-r,x+r,y+r,r*.3f,p);
            p.setColor(base.V);r*=.48f;Facet.paint(c,detail,x-r,y-r,x+r,y+r,r*.25f,p);
        }
    }
}

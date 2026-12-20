package app.iris;

import android.media.*;
import android.app.*;
import android.graphics.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.nio.*;
import java.util.*;

final class Recorder {
    volatile boolean recording,paused;
    Main m;
    AlertDialog dialog;
    TextView title,time,record,save;
    LinearLayout controls;
    MediaPlayer preview;
    Meter meter;
    File clip;
    String status;
    boolean busy,committed;
    void interrupt(){
        recording=false;
        if(preview!=null){preview.release();preview=null;}
    }
    void start(Main owner,String s){
        if(busy)return;
        if(owner.checkSelfPermission("android.permission.RECORD_AUDIO")!=0){
            owner.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},23);return;
        }
        interrupt();m=owner;status=s;committed=false;
        clip=new File(m.getFilesDir(),"preview-"+UUID.randomUUID()+".wav");
        LinearLayout panel=m.box(false);m.pad(panel,18,14);
        title=m.center("Ready to record",18,m.INK,true);m.put(panel,title,36);
        meter=new Meter();meter.setImportantForAccessibility(2);m.put(panel,meter,190);
        time=m.mono("0:00  /  0:30",16,m.INK);time.setGravity(17);m.put(panel,time,56);
        controls=m.box(true);m.put(panel,controls,56);
        record=m.button("Record",this::capture);m.add(controls,record,0,50,1);
        m.gap(controls,8);save=m.button("Save",this::commit);m.add(controls,save,0,50,1);save.setEnabled(false);save.setAlpha(.38f);
        ScrollView scroll=new ScrollView(m);scroll.addView(panel);
        dialog=m.sheet().setTitle(s+" · Greeting").setView(scroll).setNegativeButton("Cancel",null).show();
        dialog.setOnDismissListener(d->{interrupt();if(!committed&&!busy)clip.delete();});
    }
    void capture(){
        if(busy)return;
        interrupt();
        AudioRecord input=null;
        try{
            int min=AudioRecord.getMinBufferSize(8000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            input=new AudioRecord(MediaRecorder.AudioSource.MIC,8000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(4096,min*2));
            input.startRecording();if(input.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException();
        }catch(Exception e){if(input!=null)input.release();m.toast("Microphone unavailable");return;}
        final AudioRecord rec=input;
        paused=false;recording=true;busy=true;title.setText("Recording");meter.clear();
        controls.removeAllViews();TextView pause=m.button("Pause",()->{
            paused=!paused;((TextView)controls.getChildAt(0)).setText(paused?"Resume":"Pause");
            title.setText(paused?"Paused":"Recording");meter.invalidate();
        });
        m.add(controls,pause,0,52,1);m.gap(controls,6);
        TextView stop=m.button("Stop",()->recording=false);
        m.styleButton(stop,m.danger(),true);m.add(controls,stop,0,52,1);
        new Thread(()->{
            byte[] buf=new byte[480044];int n=44;
            try{
                while(recording&&n<buf.length){
                    int count=rec.read(buf,n,Math.min(960,buf.length-n));
                    if(count<=0)break;
                    if(paused)continue;
                    int peak=0;
                    for(int j=n;j+1<n+count;j+=2)peak=Math.max(peak,Math.abs((buf[j+1]<<8)|(buf[j]&255)));
                    n+=count;final float level=peak/32768f;final int sec=(n-44)/16000;
                    float progress=(n-44)/480000f;m.runOnUiThread(()->{meter.captured=progress;meter.push(level);time.setText(m.time(sec)+"  /  0:30");});
                }
            }finally{try{rec.stop();}catch(Exception ignored){}rec.release();}
            recording=false;
            ByteBuffer b=ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
            b.putInt(0x46464952).putInt(n-8).putInt(0x45564157).putInt(0x20746d66).putInt(16)
                .putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2)
                .putShort((short)16).putInt(0x61746164).putInt(n-44);
            boolean ok=n>=4044;
            try(FileOutputStream out=new FileOutputStream(clip)){out.write(buf,0,n);}
            catch(Exception e){ok=false;}
            final boolean done=ok;final int len=n;
            m.runOnUiThread(()->{
                busy=false;
                if(m.isDestroyed()||!dialog.isShowing()){clip.delete();return;}
                title.setText(done?"Review greeting":"Try a longer recording");
                time.setText(String.format(Locale.US,"%.1f seconds",(len-44)/16000.0));
                controls.removeAllViews();
                if(done){
                    TextView play=m.button("Play",this::play);m.add(controls,play,0,48,1);m.gap(controls,6);
                    meter.fill(buf,len);
                }
                m.add(controls,m.button("Retry",this::capture),0,48,1);
                if(done){m.gap(controls,6);save.setAlpha(1);save.setEnabled(true);m.add(controls,save,0,48,1);}
            });
        },"IrisCapture").start();
    }
    void play(){
        interrupt();preview=MediaPlayer.create(m,android.net.Uri.fromFile(clip));
        if(preview==null){m.toast("Preview unavailable");return;}
        title.setText("Playing");
        final MediaPlayer current=preview;
        preview.setOnCompletionListener(p->{title.setText("Review greeting");meter.invalidate();});
        preview.start();
        meter.post(new Runnable(){public void run(){
            if(preview!=current||!current.isPlaying()||!meter.isAttachedToWindow())return;
            meter.invalidate();meter.postDelayed(this,95);
        }});
    }
    void commit(){
        interrupt();if(!clip.renameTo(m.voice(status))){m.toast("Unable to save recording");return;}
        committed=true;dialog.dismiss();m.voiceChanged(status);m.fx.result("Greeting saved",null);
    }
    final class Meter extends View {
        float captured;final float[] bars=new float[48];final Paint p=new Paint(3);
        final Path outline=new Path(),portion=new Path();
        final PathMeasure length=new PathMeasure();
        final Shader glass=new LinearGradient(-1,-1,1,1,m.V,Aurora.alpha(m.V,9),Shader.TileMode.CLAMP);
        Meter(){super(m);Facet.build(outline,-1,-1,1,1,.34f);length.setPath(outline,true);p.setStrokeCap(Paint.Cap.ROUND);}
        void clear(){captured=0;Arrays.fill(bars,0);invalidate();}
        void push(float v){System.arraycopy(bars,1,bars,0,bars.length-1);bars[47]=v;invalidate();}
        void fill(byte[] data,int len){
            clear();
            for(int i=44;i+1<len;i+=2){
                int k=(i-44)*48/(len-44);
                bars[k]=Math.max(bars[k],Math.abs((data[i+1]<<8)|(data[i]&255))/32768f);
            }invalidate();
        }
        protected void onDraw(Canvas c){
            float y=getHeight()/2f,x=getWidth()/2f,r=Math.min(x,y)*.78f;
            if(r<1)return;
            float step=r/43f;
            float fraction=recording?captured:preview!=null&&preview.isPlaying()?preview.getCurrentPosition()/(float)Math.max(1,preview.getDuration()):0;
            int index=recording?47:Math.min(47,(int)(fraction*48));
            float power=(recording&&!paused||preview!=null&&preview.isPlaying())?(float)Math.sqrt(bars[index]):0;
            float core=r*(.70f+power*.095f*m.fx.gain());
            p.setStyle(Paint.Style.FILL);
            c.save();c.translate(x,y);c.scale(core,core);
            p.setShader(glass);p.setAlpha((int)(53+power*128));c.drawPath(outline,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f/core);p.setColor(Aurora.alpha(m.V,130));c.drawPath(outline,p);
            c.restore();
            c.save();c.translate(x,y);c.scale(r,r);
            p.setStrokeWidth(1.5f/r);p.setColor(Aurora.alpha(m.V,95));c.drawPath(outline,p);
            if(fraction>0){
                portion.rewind();length.getSegment(0,length.getLength()*fraction,portion,true);
                p.setColor(m.V);p.setStrokeWidth(m.dp(2)/r);c.drawPath(portion,p);
            }
            c.restore();
            p.setStrokeWidth(step*.55f);
            for(int i=0;i<bars.length;i++){
                float h=(float)Math.sqrt(bars[i])*r*.42f;
                p.setColor(bars[i]==0?m.SUB:m.V);c.drawLine(x+(i-23.5f)*step,y-h,x+(i-23.5f)*step,y+h+.5f,p);
            }
        }
    }
}

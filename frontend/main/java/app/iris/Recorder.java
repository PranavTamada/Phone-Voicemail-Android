package app.iris;

import android.app.*;
import android.graphics.*;
import android.widget.*;
import android.view.*;
import app.iris.data.PcmFile;
import java.util.*;

/** The greeting recording sheet. GreetingRecorder owns the microphone. */
final class Recorder implements GreetingRecorder.Listener {
    private GreetingRecorder tape;
    Main m;
    AlertDialog dialog;
    TextView title,time,record,save;
    LinearLayout controls;

    Meter meter;
    PcmFile.Item clip;
    java.util.function.Consumer<PcmFile.Item> saveClip;
    void interrupt(){
        if(tape!=null)tape.stop();
        if(m!=null)m.mail.playback.stop();
    }
    void start(Main owner,String s,java.util.function.Consumer<PcmFile.Item> accepted){
        if(tape!=null && tape.busy)return;
        if(owner.checkSelfPermission("android.permission.RECORD_AUDIO")!=0){
            owner.mail.confirm("Record a greeting?","The microphone is used only while recording your own greeting outside calls.","Continue",()->owner.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},23));return;
        }
        interrupt();m=owner;saveClip=accepted;clip=null;
        tape=new GreetingRecorder(m.mail,m.mail.playback,this);
        LinearLayout panel=m.box(false);m.pad(panel,18,14);
        title=m.center("Ready to record",18,m.INK,true);title.setSingleLine(false);m.put(panel,title,-2);
        meter=new Meter();meter.setImportantForAccessibility(2);m.put(panel,meter,190);
        time=m.mono("0:00",16,m.INK);time.setGravity(17);m.put(panel,time,56);
        controls=m.box(true);m.put(panel,controls,56);
        record=m.button("Record",this::capture);m.add(controls,record,0,50,1);
        m.gap(controls,8);save=m.button("Save",this::commit);m.add(controls,save,0,50,1);save.setEnabled(false);save.setAlpha(.38f);
        ScrollView scroll=new ScrollView(m);scroll.addView(panel);
        dialog=m.sheet().setTitle(s+" · Greeting").setView(scroll).setNegativeButton("Cancel",null).show();
        AlertDialog current=dialog;
        GreetingRecorder ready=tape;
        m.mail.run(ready::available,left->{if(current==dialog && !ready.busy && clip==null)time.setText(left>0?m.time(left)+" available":"Check space and audio support");},()->{});
        dialog.setOnDismissListener(d->{interrupt();m.mail.discard(clip);clip=null;saveClip=null;});
    }
    void capture(){
        if(tape.busy)return;
        interrupt();
        if(!m.mail.playback.safe()){m.toast("Finish calls before recording a greeting");return;}
        title.setText("Recording");meter.clear();
        controls.removeAllViews();TextView pause=m.button("Pause",()->{
            tape.paused=!tape.paused;((TextView)controls.getChildAt(0)).setText(tape.paused?"Resume":"Pause");
            title.setText(tape.paused?"Paused":"Recording");meter.invalidate();
        });
        m.add(controls,pause,0,52,1);m.gap(controls,6);
        TextView stop=m.button("Stop",tape::stop);
        m.styleButton(stop,m.danger(),true);m.add(controls,stop,0,52,1);
        m.mail.discard(clip);clip=null;
        tape.start();
    }
    @Override public void level(long sec,long left,float level){
        meter.captured=sec/(float)Math.max(1,sec+left);meter.push(level);
        title.setText(left<30?"Almost full · stopping soon":"Recording");
        time.setText(m.time(sec)+"  ·  "+m.time(Math.max(0,left))+" left");
    }
    @Override public void finished(PcmFile.Item audio,String note,float[] peaks){
        if(m.isDestroyed()||!dialog.isShowing()||!m.mail.resumed){m.mail.discard(audio);dialog.dismiss();return;}
        clip=audio;title.setText(note);
        time.setText(audio==null?"":String.format(Locale.US,"%.1f seconds",audio.millis/1000d));
        controls.removeAllViews();
        if(audio!=null){
            m.add(controls,m.button("Play",()->m.mail.playback.preview(audio.id)),0,48,1);m.gap(controls,6);
            meter.clear();System.arraycopy(peaks,0,meter.bars,0,peaks.length);
        }
        m.add(controls,m.button("Retry",this::capture),0,48,1);
        if(audio!=null){m.gap(controls,6);save.setAlpha(1);save.setEnabled(true);m.add(controls,save,0,48,1);}
    }
    void commit(){
        if(clip==null || tape.busy)return;
        saveClip.accept(clip);clip=null;dialog.dismiss();
    }
    final class Meter extends View {
        float captured;final float[] bars=new float[48];final Paint p=new Paint(3);
        final Path outline=new Path(),portion=new Path();
        final PathMeasure length=new PathMeasure();
        final Shader glass=new LinearGradient(-1,-1,1,1,m.V,Aurora.alpha(m.V,9),Shader.TileMode.CLAMP);
        Meter(){super(m);Facet.build(outline,-1,-1,1,1,.34f);length.setPath(outline,true);p.setStrokeCap(Paint.Cap.ROUND);}
        void clear(){captured=0;Arrays.fill(bars,0);invalidate();}
        void push(float v){System.arraycopy(bars,1,bars,0,bars.length-1);bars[47]=v;invalidate();}
        protected void onDraw(Canvas c){
            float y=getHeight()/2f,x=getWidth()/2f,r=Math.min(x,y)*.78f;
            if(r<1)return;
            float step=r/43f;
            boolean recording=tape!=null && tape.recording,paused=tape!=null && tape.paused;
            float fraction=recording?captured:0;
            int index=recording?47:Math.min(47,(int)(fraction*48));
            float power=(recording&&!paused)?(float)Math.sqrt(bars[index]):0;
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

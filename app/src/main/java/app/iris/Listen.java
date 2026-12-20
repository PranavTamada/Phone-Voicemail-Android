package app.iris;
import android.app.AlertDialog;
import android.media.*;
import android.util.Base64;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class Listen {
    final Main m;
    final Mailbox server;
    volatile boolean stopped;
    AlertDialog dialog;
    TextView label;
    Listen(Main owner){m=owner;server=new Mailbox(m);}
    void show(){
        m.stop();
        label=m.center("Checking mailbox…",16,m.INK,true);
        label.setSingleLine(false);m.pad(label,20,24);
        dialog=m.sheet().setTitle(server.url.startsWith("http://127.")?"Test monitor":"Mailbox monitor").setView(label)
            .setNegativeButton("Stop",null).show();
        dialog.setOnDismissListener(d->{stopped=true;if(m.listen==this)m.listen=null;});
        new Thread(this::stream,"IrisListener").start();
    }
    void status(String s){m.runOnUiThread(()->{if(!stopped)label.setText(s);});}
    void close(){stopped=true;dialog.dismiss();}
    void stream(){
        AudioManager manager=m.getSystemService(AudioManager.class);
        AudioAttributes attr=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        AudioFocusRequest focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attr).setOnAudioFocusChangeListener(change->{
                if(change<0)m.runOnUiThread(this::close);
            }).build();
        AudioTrack track=null;
        int offset=0,written=0;
        String id="";
        long until=android.os.SystemClock.elapsedRealtime()+120000;
        try{
            while(!stopped){
                if(id.isEmpty()&&android.os.SystemClock.elapsedRealtime()>until){status("No message arrived in two minutes.");return;}
                JSONObject data=new JSONObject(new String(server.request("/live?id="+id+"&offset="+offset,null),StandardCharsets.UTF_8));
                if(stopped)return;
                String state=data.getString("state");
                if(state.equals("idle")||state.equals("buffering")){
                    status(state.equals("idle")?"Waiting for a caller to leave a message…":"Buffering…");
                    Thread.sleep(850);continue;
                }
                if(data.has("id")){
                    String key=data.getString("id");
                    if(!key.matches("[a-f0-9]{32}")||(!id.isEmpty()&&!id.equals(key)))throw new java.io.IOException();
                    id=key;offset=data.getInt("offset");
                    byte[] audio=Base64.decode(data.getString("pcm"),Base64.DEFAULT);
                    if(audio.length>32000||audio.length%2!=0)throw new java.io.IOException();
                    if(audio.length>0){
                        if(track==null){
                            if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                                status("Audio is busy. Try again after your call.");return;
                            }
                            track=new AudioTrack.Builder().setAudioAttributes(attr).setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(8000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                                .setBufferSizeInBytes(Math.max(12000,AudioTrack.getMinBufferSize(8000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT))).build();
                            track.play();
                        }
                        status((data.optBoolean("test")||server.url.startsWith("http://127.")?"Receiving test audio":"Receiving server audio")+"   ·   "+m.time(offset/16000));
                        for(int i=0;i<audio.length&&!stopped;){
                            int n=track.write(audio,i,Math.min(1600,audio.length-i));
                            if(n<=0)throw new java.io.IOException();
                            i+=n;written+=n/2;
                        }
                    }
                }
                if(state.equals("receiving")&&data.optString("pcm").isEmpty())status("Waiting for more audio…");
                if(state.equals("ended")){
                    long deadline=android.os.SystemClock.elapsedRealtime()+1800;
                    while(!stopped&&track!=null&&track.getPlaybackHeadPosition()<written&&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(40);
                    status("Recording ended. Check your inbox for the saved message.");
                    m.runOnUiThread(()->{if(!stopped)server.download();});return;
                }
                Thread.sleep(220);
            }
        }catch(Exception e){status("Live audio unavailable. Check pairing, network and server version.");}
        finally{
            if(track!=null)track.release();
            manager.abandonAudioFocusRequest(focus);
        }
    }
}

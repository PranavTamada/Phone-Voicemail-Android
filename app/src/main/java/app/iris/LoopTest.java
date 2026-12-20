package app.iris;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.telecom.*;
import android.view.*;
import android.widget.*;
import java.io.*;

/** One explicitly armed call. Playback uses the physical speaker, never a recording API. */
final class LoopTest {
    static final String TONE="Test tones", PUBLIC="Saved announcement", STATUS="Current status recording";
    static final long WINDOW=600000;
    static boolean armed(SharedPreferences p){
        long left=p.getLong("testUntil",0)-System.currentTimeMillis();
        return left>0&&left<=WINDOW;
    }
    static boolean excluded(Context ctx,String id){
        Rules r=new Rules(ctx);
        return r.prefs.getBoolean("trusted:"+id,false)||"Family".equals(r.people.optString(id))
            ||r.prefs.getBoolean("spam:"+id,false);
    }
    static String reason(Context ctx){
        AudioManager a=ctx.getSystemService(AudioManager.class);
        if(a.getStreamVolume(AudioManager.STREAM_MUSIC)==0)return "Raise media volume first";
        if(a.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL||
           ctx.getSystemService(NotificationManager.class).getCurrentInterruptionFilter()!=NotificationManager.INTERRUPTION_FILTER_ALL)
            return "Turn off silent mode and Do Not Disturb";
        for(AudioDeviceInfo dev:a.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
            int t=dev.getType();
            if(t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||t==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||
               t==AudioDeviceInfo.TYPE_WIRED_HEADSET||t==AudioDeviceInfo.TYPE_WIRED_HEADPHONES||
               t==AudioDeviceInfo.TYPE_USB_HEADSET||t==AudioDeviceInfo.TYPE_USB_DEVICE||
               t==AudioDeviceInfo.TYPE_HEARING_AID||t==AudioDeviceInfo.TYPE_BLE_HEADSET||
               t==AudioDeviceInfo.TYPE_BLE_SPEAKER||t==AudioDeviceInfo.TYPE_BLE_BROADCAST)return "Disconnect external audio devices";
        }
        return null;
    }
    static File clip(Context ctx,String choice){
        if(choice.equals(TONE))return null;
        Rules r=new Rules(ctx);r.resolve();
        return new File(ctx.getFilesDir(),"voice-"+Rules.hash(choice.equals(PUBLIC)?PhoneTools.PUBLIC:r.active)+".wav");
    }
    static void configure(Main m){
        SharedPreferences p=m.prefs;
        LinearLayout form=m.form();
        m.wrap(form,"One incoming call · expires in 10 minutes",15,m.V);
        m.gap(form,8);
        m.wrap(form,"The caller can hear your room. Their voice plays aloud. Echo cancellation may erase the greeting. Use a second phone in a different room and a caller who agrees to test.",14,m.INK);
        m.gap(form,8);
        if(armed(p))m.wrap(form,"Armed for "+p.getString("testNumber",""),15,m.V);
        m.wrap(form,p.getString("testResult","No test yet"),13,m.SUB);
        EditText number=new EditText(m);number.setInputType(3);number.setText(p.getString("testNumber",""));
        m.input(form,number,"Test caller","+91 …");
        String[] choices={TONE,PUBLIC,STATUS};
        String[] choice={p.getString("testClip",TONE)};
        TextView source=m.text(choice[0],16,m.V,true);
        m.click(source,()->m.directory.show("Play through speaker",choices,i->{choice[0]=choices[i];source.setText(choice[0]+"  ▾");}));
        source.setText(choice[0]+"  ▾");m.put(form,source,48);
        m.wrap(form,"Use Greeting only to import an announcement, or record a greeting for your current status. Family and trusted callers are excluded.",13,m.SUB);
        int[] delay={p.getInt("testDelay",15)};
        TextView timing=m.text("",15,m.INK,true);
        Runnable label=()->timing.setText("Answer after "+delay[0]+" seconds  ▾");
        label.run();m.click(timing,()->m.directory.show("Ring first",new String[]{"5 seconds","10 seconds","15 seconds","20 seconds","25 seconds"},i->{delay[0]=(i+1)*5;label.run();}));
        m.put(form,timing,48);
        TextView vol=m.text("",15,m.INK,true);m.put(form,vol,28);
        SeekBar volume=new SeekBar(m);volume.setMax(80);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar v){}
            public void onStopTrackingTouch(SeekBar v){}
            public void onProgressChanged(SeekBar v,int i,boolean user){vol.setText("Playback · "+(20+i)+"% of media volume");}
        });
        volume.setProgress(p.getInt("testVolume",70)-20);
        vol.setText("Playback · "+(20+volume.getProgress())+"% of media volume");m.put(form,volume,45);
        AlertDialog d=m.sheet().setTitle("Acoustic auto-answer").setView(m.scroll(form)).setNegativeButton("Close",null)
            .setNeutralButton("Disable",(a,b)->{
                p.edit().remove("testUntil").apply();
                if(Calls.service!=null)Calls.service.test.cancelWaiting();
                m.render();m.toast("Auto-answer disabled");
            }).setPositiveButton("Arm once",null).show();
        d.getButton(-1).setOnClickListener(v->{
            String id=Directory.key(number.getText().toString().trim());
            if(!id.matches("\\+?[0-9]{7,15}")){number.setError("Enter a complete caller number");return;}
            if(!m.isDialer()){m.toast("Set Iris as the default phone app first");return;}
            if(Calls.current!=null){m.toast("Finish your call first");return;}
            if(excluded(m,id)){m.toast("Choose a caller outside Family, trusted and spam lists");return;}
            String why=reason(m);if(why!=null){m.toast(why);return;}
            File f=clip(m,choice[0]);
            if(f!=null&&!f.isFile()){m.toast("No saved recording. Select Test tones or save a greeting first.");return;}
            m.sheet().setTitle("Answer "+id+" automatically?").setMessage("After "+delay[0]+" seconds, Iris will answer on speaker with the microphone live, play "+choice[0]+" and hang up. Caller ID can be spoofed. Only arm in a private space.")
              .setNegativeButton("Cancel",null).setPositiveButton("Arm test",(x,i)->{
                p.edit().putString("testNumber",id).putString("testClip",choice[0]).putInt("testDelay",delay[0])
                  .putInt("testVolume",20+volume.getProgress()).putLong("testUntil",System.currentTimeMillis()+WINDOW)
                  .putString("testResult","Waiting for one call").apply();
                d.dismiss();m.render();m.toast("Armed for 10 minutes");
              }).show();
        });
    }

    final Calls service;
    final Handler handler=new Handler(Looper.getMainLooper());
    Call target;
    MediaPlayer player;
    boolean answered,prepared,playing,requested;
    long deadline,routeLimit;
    LoopTest(Calls service){this.service=service;}
    SharedPreferences prefs(){return service.getSharedPreferences("iris",0);}
    String label(){
        if(target==null)return "";
        if(!answered)return "Auto-answer in "+Math.max(0,(deadline-SystemClock.elapsedRealtime()+999)/1000)+"s · Cancel";
        return playing?"Playing aloud · Mic live":"Auto-answer · Mic live";
    }
    void begin(Call c){
        SharedPreferences p=prefs();
        if(!armed(p)||c.getState()!=Call.STATE_RINGING||!Directory.key(Calls.number(c)).equals(p.getString("testNumber","")))return;
        p.edit().remove("testUntil").apply();
        if(target!=null||service.active.size()!=1){p.edit().putString("testResult","Skipped · another call").apply();return;}
        target=c;answered=prepared=playing=requested=false;
        deadline=SystemClock.elapsedRealtime()+1000L*p.getInt("testDelay",15);
        try{
            String why=unsafe();if(why!=null){finish(why);return;}
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            File f=clip(service,p.getString("testClip",TONE));
            if(f==null){
                try(android.content.res.AssetFileDescriptor fd=service.getResources().openRawResourceFd(R.raw.loop_test)){
                    player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
                }
            }else player.setDataSource(f.getAbsolutePath());
            for(AudioDeviceInfo dev:service.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_OUTPUTS))
                if(dev.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){player.setPreferredDevice(dev);break;}
            float gain=p.getInt("testVolume",70)/100f;player.setVolume(gain,gain);
            player.setOnPreparedListener(mp->{if(mp==player)prepared=true;});
            player.setOnCompletionListener(mp->{if(mp==player)finish("Playback finished · ask the caller what they heard");});
            player.setOnErrorListener((mp,a,b)->{if(mp==player)finish("Playback failed");return true;});
            player.prepareAsync();
            handler.post(this::tick);
        }catch(Exception e){finish("Could not load the greeting");}
    }
    String unsafe(){
        Call.Details d=target.getDetails();
        String id=Directory.key(Calls.number(target));
        if(service.active.size()!=1||Calls.group(target)||d.getCallDirection()!=Call.Details.DIRECTION_INCOMING||
           d.getHandlePresentation()!=TelecomManager.PRESENTATION_ALLOWED||d.getVideoState()!=VideoProfile.STATE_AUDIO_ONLY||
           !id.equals(prefs().getString("testNumber",""))||excluded(service,id))return "Call excluded";
        for(CallOutputs.Option o:service.outputs.options)
            if(o.route==CallAudioState.ROUTE_BLUETOOTH||o.route==CallAudioState.ROUTE_WIRED_HEADSET)return "Headset connected";
        return reason(service);
    }
    void cancelWaiting(){if(target!=null&&!answered)finish("Manual control");}
    void tick(){
        if(target==null)return;
        try{
            int state=target.getState();
            long now=SystemClock.elapsedRealtime();
            if(Calls.current!=target||(!answered&&state!=Call.STATE_RINGING)){finish("Test cancelled");return;}
            String why=unsafe();if(why!=null){finish(why);return;}
            if(!answered){
                if(Calls.screen!=null)Calls.screen.testLabel();
                if(now>=deadline){
                    boolean speaker=false;
                    for(CallOutputs.Option o:service.outputs.options)if(o.route==CallAudioState.ROUTE_SPEAKER)speaker=true;
                    if(!speaker||!prepared||player.getDuration()<200||player.getDuration()>30500){finish("Speaker or greeting unavailable");return;}
                    service.stopAnnouncement();answered=true;routeLimit=now+5000;
                    target.answer(VideoProfile.STATE_AUDIO_ONLY);
                }
            }else if(!playing){
                if(now>routeLimit){finish("Call or speaker did not connect");return;}
                if(state==Call.STATE_ACTIVE){
                    CallOutputs out=service.outputs;
                    if(out.muted){finish("Microphone muted");return;}
                    if(out.active!=null&&out.active.route==CallAudioState.ROUTE_SPEAKER){
                        player.start();playing=true;deadline=now+player.getDuration()+1500;
                        service.update(false);
                        if(Calls.screen!=null)Calls.screen.testLabel();
                    }else if(!requested){
                        for(CallOutputs.Option o:out.options)if(o.route==CallAudioState.ROUTE_SPEAKER){requested=true;out.choose(o.id);break;}
                    }
                }
            }else{
                CallOutputs.Option current=service.outputs.active;
                if(state!=Call.STATE_ACTIVE||current==null||current.route!=CallAudioState.ROUTE_SPEAKER||service.outputs.muted||now>deadline){
                    finish("Playback interrupted");return;
                }
            }
            if(target!=null)handler.postDelayed(this::tick,answered?200:Math.min(1000,Math.max(50,deadline-now)));
        }catch(RuntimeException e){finish("Test interrupted");}
    }
    void finish(String message){
        if(target==null)return;
        handler.removeCallbacksAndMessages(null);
        Call c=target;target=null;
        if(player!=null){player.release();player=null;}
        if(answered&&c.getState()!=Call.STATE_DISCONNECTED)try{c.disconnect();}catch(RuntimeException ignored){}
        prefs().edit().putString("testResult",message).apply();
        if(Calls.screen!=null)Calls.screen.testLabel();
        if(Calls.service==service&&Calls.current==c)handler.post(()->{if(Calls.service==service)service.update(false);});
    }
}

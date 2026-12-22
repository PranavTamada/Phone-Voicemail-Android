package app.iris;

import android.app.role.RoleManager;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.VoicemailContract.Voicemails;
import java.io.IOException;
import java.util.*;

/** Read-only access to audio already deposited in Android's voicemail provider. */
abstract class CarrierInbox {
    static final String ACCESS="com.android.voicemail.permission.ADD_VOICEMAIL";
    private final Context context;
    final Handler main=new Handler(Looper.getMainLooper());
    boolean visible,registered,checking;
    int generation;
    String lastResult="";
    private final Runnable refresh=()->scan(false);
    private final ContentObserver changes=new ContentObserver(main){
        public void onChange(boolean self){
            if(!visible||!enabled())return;
            main.removeCallbacks(refresh);main.postDelayed(refresh,600);
        }
    };
    CarrierInbox(Context context){
        this.context=context;
    }
    private SharedPreferences prefs(){return context.getSharedPreferences("iris",0);}
    /** The status text or the busy state changed. */
    abstract void update();
    /** The provider can no longer be read. */
    abstract void clear();
    abstract void listed(List<InboxItem> rows);
    abstract void answer(String outcome);

    boolean permitted(){return context.checkSelfPermission(ACCESS)==0;}
    boolean dialer(){return context.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER);}
    boolean enabled(){return prefs().getBoolean("sync",false);}
    boolean hidden(String key){return prefs().getBoolean("hide"+key,false);}
    String summary(){
        if(!dialer())return "Phone role required";
        if(!permitted())return "Tap Check now to allow voicemail access.";
        if(checking)return "Checking Android’s inbox…";
        if(!lastResult.isEmpty())return lastResult;
        return enabled()?"Refresh while Iris is open":"Check for existing recordings";
    }
    void opened(){
        if(visible&&enabled()&&dialer()&&permitted()){
            observe();scan(false);
        }
    }
    void start(){
        visible=true;
        if(!dialer()||!permitted()){clear();update();return;}
        if(enabled()){observe();scan(false);}
    }
    void observe(){
        if(!visible||registered||!dialer()||!enabled()||!permitted())return;
        try{
            context.getContentResolver().registerContentObserver(Voicemails.CONTENT_URI,true,changes);
            registered=true;
        }catch(SecurityException ignored){}
    }
    void stop(){
        visible=false;generation++;checking=false;
        main.removeCallbacks(refresh);
        if(registered){context.getContentResolver().unregisterContentObserver(changes);registered=false;}
    }
    void scan(boolean manual){
        if(!visible||checking||!dialer()||!permitted())return;
        checking=true;update();
        final int seq=++generation;
        new Thread(()->{
            List<InboxItem> list=new ArrayList<>();
            String result;boolean ok=false;
            try(Cursor c=context.getContentResolver().query(Voicemails.CONTENT_URI,
                new String[]{Voicemails._ID,Voicemails.NUMBER,Voicemails.DATE,Voicemails.DURATION,Voicemails.TRANSCRIPTION,Voicemails.HAS_CONTENT},null,null,null)){
                if(c==null)throw new IOException();
                int pending=0;
                while(c.moveToNext()){
                    String k="v"+c.getLong(0);if(hidden(k))continue;
                    if(c.getInt(5)==0){pending++;continue;}
                    Uri u=ContentUris.withAppendedId(Voicemails.CONTENT_URI,c.getLong(0));
                    String n=c.getString(1),s=c.getString(4);
                    list.add(new InboxItem(k,n==null||n.isEmpty()?"Private":PhoneBook.lookup(prefs(),n),
                            s==null||s.isEmpty()?"Carrier voicemail":s,c.getLong(2),u,c.getInt(3)));
                }
                ok=true;
                if(list.isEmpty())result=pending>0?"Messages listed, but no audio is available.":"No voicemail audio available to Iris.";
                else result=list.size()==1?"1 recording listed in Android":"Android lists "+list.size()+" recordings";
            }catch(SecurityException e){result="Android denied access to device voicemail.";}
            catch(Exception e){result="The device voicemail provider is unavailable.";}
            final String outcome=result;final boolean success=ok;
            main.post(()->{
                if(!visible||seq!=generation)return;
                checking=false;lastResult=outcome;update();
                if(success){
                    list.removeIf(row->hidden(row.key));
                    listed(list);
                }else clear();
                if(manual)answer(outcome);
            });
        },"IrisDeviceInbox").start();
    }
}

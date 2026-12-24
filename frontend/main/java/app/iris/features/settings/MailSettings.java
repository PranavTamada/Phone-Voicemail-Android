package app.iris;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import app.iris.domain.Catalog;
import app.iris.domain.Catalog.Message;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

final class MailSettings {
    final Main m;
    final LocalMail mail;
    String pending;
    MailSettings(LocalMail owner){mail=owner;m=mail.m;}
    String on(boolean value){return value?"On":"Off";}
    void show(){
        if(!mail.available())return;
        Catalog c=mail.data;
        Catalog.Greeting g=c.greetings.get(c.fallback);
        // Ordinary Iris cannot answer a SIM call, so it offers nothing that only changes an answered call.
        boolean answers=Voicemail.device();
        Map<String,Runnable> rows=new LinkedHashMap<>();
        if(answers)rows.put("Enable voicemail · "+on(c.voicemailEnabled),()->mail.update(x->x.voicemailEnabled=!x.voicemailEnabled,this::show));
        if(answers)rows.put("Automatic voicemail · "+VoicemailScreens.automaticState(m)+"",
            ()->VoicemailScreens.automatic(m));
        rows.put("Default greeting · "+(g==null?"Choose":g.name),()->mail.greetings.choose(row->mail.greetings.setDefault(row.id)));
        rows.put("Personal greetings",mail.greetings::show);
        rows.put("Schedules and assignments",mail.rules::show);
        if(answers)rows.put("Silence detection · "+(c.silenceSeconds==0?"Until disconnect":c.silenceSeconds+" seconds"),this::silence);
        rows.put("Reply recording · "+on(c.recordReplies),()->mail.confirm("Reply recording",
            "Replies require a greeting that explains recording and consent from participants. Turning this off blocks reply greetings. Greeting-only clips remain usable.",
            c.recordReplies?"Turn off":"Turn on",()->mail.update(x->x.recordReplies=!x.recordReplies,this::show)));
        if(answers)rows.put("Wait for speech · "+(c.silenceSeconds==0?"Disabled":c.waitSeconds+" seconds"),()->{
            if(c.silenceSeconds==0){silence();return;}
            mail.number("Wait for speech in seconds",c.waitSeconds,1,60,v->mail.update(x->x.waitSeconds=v,this::show));
        });
        rows.put("Answer unsaved callers · "+on(c.unknown),()->mail.update(x->x.unknown=!x.unknown,this::show));
        rows.put("Allow suspected spam · "+on(c.spam),()->mail.update(x->x.spam=!x.spam,this::show));
        rows.put("Calendar busy times · "+on(c.calendar),this::calendar);
        rows.put("Storage and privacy",this::storage);
        rows.put("Notifications",this::notifications);
        if(answers){
            rows.put("Voicemail session",this::diagnostics);

        }
        List<Runnable> actions=new ArrayList<>(rows.values());
        mail.choose("Voicemail settings",new ArrayList<>(rows.keySet()),i->actions.get(i).run());
    }
    private void notifications(){
        try{m.startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,m.getPackageName()));}
        catch(RuntimeException missing){m.toast("Open Android settings for Iris notifications");}
    }
    void compatibility(){m.checks.show();}
    void silence(){silence(this::show);}
    void silence(Runnable done){
        mail.choose("End a reply after silence",Arrays.asList("Automatic · 8 seconds","Extended pauses · 20 seconds",
            "Until disconnect · no silence or initial timeout","Custom pause in seconds"),i->{
            if(i==3)mail.number("Quiet seconds after speech",Math.max(1,mail.data.silenceSeconds),1,999999,
                n->mail.update(x->x.silenceSeconds=n,done));
            else mail.update(x->x.silenceSeconds=new int[]{8,20,0}[i],done);
        });
    }
    void calendar(){
        if(mail.data.calendar){mail.update(c->c.calendar=false,this::show);return;}
        mail.confirm("Read calendar busy times?","Iris checks time ranges on this device for opted-in rules. Event titles are never requested.","Continue",()->{
            if(m.checkSelfPermission(Manifest.permission.READ_CALENDAR)!=0)m.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR},84);
            else mail.update(c->c.calendar=true,this::show);
        });
    }
    void diagnostics(){VoicemailScreens.settings(m);}
    String space(long bytes){return android.text.format.Formatter.formatShortFileSize(m,bytes);}
    void storage(){
        if(!mail.available())return;
        Catalog c=mail.data;
        mail.choose("Private library · "+space(mail.used)+" · "+space(mail.free)+" free",Arrays.asList(
            "Keep messages · "+mail.inbox.policy(c.keepDays),"Keep in bin · "+mail.inbox.policy(c.binDays),
            "Recycle bin · "+c.inbox(null,true).size(),"Biometric or device lock · "+on(mail.lock.enabled()),
            "Encrypted local backup","Restore into empty library","Verify recordings","Review earlier files"),i->{
            switch(i){
                case 0:case 1:
                    mail.number("Days · 0 keeps forever",i==0?c.keepDays:c.binDays,0,36500,n->
                        mail.confirm("Change retention?",n==0?"Keep indefinitely.":(i==0?"Move messages to the bin after ":"Permanently delete bin items after ")+n+
                            " days, including existing items. Protected messages are skipped.","Save",()->mail.update(x->{
                                if(i==0)x.keepDays=n;else x.binDays=n;x.expire(System.currentTimeMillis());
                            },this::storage)));break;
                case 2:mail.inbox.bin();break;
                case 3:
                    if(!mail.lock.enabled()&&!m.getSystemService(KeyguardManager.class).isDeviceSecure()){m.toast("Set a device screen lock first");return;}
                    m.prefs.edit().putBoolean("privateLock",!mail.lock.enabled()).apply();
                    if(mail.lock.enabled()){mail.lock.cover();mail.lock.resume();}else storage();
                    break;
                case 4:mail.confirm("Back up local voicemail?","Includes caller identifiers, greetings, rules, messages and the bin. Use a private local folder and retain the passphrase.","Choose folder",
                    ()->create(92,"application/octet-stream","Iris-backup.iris"));break;
                case 5:
                    if(!c.audio().isEmpty() || !c.groups.isEmpty()){m.toast("Restore requires an empty library. Existing items are kept.");return;}
                    mail.confirm("Restore a local backup?","Restores voicemail preferences and contact references. Calendar access stays off. Review assignments after restore.","Choose backup",()->m.pick("*/*",93));break;
                case 6:mail.run(()->{
                    int bad=0;for(String id:c.audio())try{mail.vault.verify(id);}catch(Exception e){bad++;}
                    return bad;
                },bad->m.toast(bad==0?"All stored recordings verified":bad+" damaged or missing files"),()->m.toast("Verification unavailable"));break;
                case 7:legacy();break;
            }
        });
    }
    void legacy(){
        mail.run(()->{
            List<File> files=new ArrayList<>();
            for(File f:LegacyMail.candidates(m))if((ReplyFiles.legacy(f.getName()) || f.getName().matches("b[0-9a-f]{32}|i[0-9]{13}|voice-[a-f0-9]{64}[.]wav"))
                && !m.prefs.getBoolean("hide"+f.getName(),false))files.add(f);
            return files;
        },files->{
            if(files.isEmpty()){m.toast("No earlier files awaiting review");return;}
            List<String> labels=new ArrayList<>();
            for(int i=0;i<files.size();i++)labels.add("Earlier file "+(i+1));
            mail.choose("Unconverted private files",labels,i->mail.confirm("Import a decoded copy?",
                "The original stays in private storage. Copies are unassigned until you link a contact.","Import",()->mail.importAudio("",Uri.fromFile(files.get(i)))));
        },()->m.toast("Earlier files unavailable"));
    }
    void export(Message row){
        if(!mail.available() || row.deleted!=0)return;
        m.sheet().setTitle("Export an unencrypted WAV?")
            .setMessage("Export to a local folder or save in Downloads/Iris. Other apps with access can read this copy. Deleting the original keeps exported copies.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Export",(d,i)->{
                if(!mail.available())return;
                pending=row.id;create(91,"audio/wav",ReplyFiles.name(row.date));
            })
            .setNeutralButton("Downloads",(d,i)->{
                if(!mail.available())return;
                mail.run(()->{ReplyFiles.export(m.getContentResolver(),mail.vault,row.id);return true;},
                    ok->m.toast("WAV saved in Downloads/Iris"),()->m.toast("Export failed. The original is unchanged."));
            }).show();
    }
    void importReply(){
        mail.confirm("Import an Iris reply?","Choose a WAV exported from Iris. Iris keeps a private encrypted copy without assigning a caller. Your original stays in place.",
            "Choose WAV",()->m.pick("audio/*",94));
    }
    void create(int code,String type,String title){
        try{m.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_LOCAL_ONLY,true).putExtra(Intent.EXTRA_TITLE,title),code);}
        catch(Exception e){m.toast("Local file picker unavailable");}
    }
    void document(int code,Uri uri){
        if(code==95){
            String audio=pending;pending=null;
            if(audio==null)return;
            mail.run(()->{
                boolean linked=false;
                for(Catalog.Greeting g:mail.vault.load().greetings.values())if(audio.equals(g.audio))linked=true;
                if(!linked || !mail.vault.verify(audio))throw new IOException();
                try(OutputStream out=m.getContentResolver().openOutputStream(uri,"wt")){mail.vault.export(audio,out);}
                return true;
            },ignored->m.toast("Greeting exported"),()->m.toast("Export failed. The original is unchanged."));
            return;
        }
        if(code==94){
            String id=Catalog.id();
            mail.update(c->{
                app.iris.data.PcmFile.Item wav=ReplyFiles.read(mail.vault,m.getContentResolver().openInputStream(uri));
                Message row=new Message();row.id=id;row.label="Imported Iris reply";
                row.audio=wav.id;row.duration=wav.millis;c.messages.put(row.id,row);
            },true,()->mail.inbox.open("l"+id),()->m.toast("Choose a valid Iris WAV and check storage."));
            return;
        }
        if(code==91){
            Message row=mail.data.messages.get(pending);pending=null;
            if(row==null || row.deleted!=0){m.toast("Message unavailable");return;}
            mail.run(()->{
                try(OutputStream out=m.getContentResolver().openOutputStream(uri,"wt")){mail.vault.export(row.audio,out);}
                return true;
            },ok->m.toast("WAV exported"),()->m.toast("Could not export WAV"));
            return;
        }
        LinearLayout form=m.form();EditText pass=new EditText(m);pass.setSingleLine();
        pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setSaveEnabled(false);pass.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        m.input(form,pass,"Passphrase","At least 12 characters");
        m.wrap(form,"No reset or recovery is available for a lost passphrase.",14,m.SUB);
        AlertDialog d=m.sheet().setTitle(code==92?"Encrypt backup":"Unlock backup").setView(m.scroll(form))
            .setNegativeButton("Cancel",null).setPositiveButton("Continue",null).show();
        d.getButton(-1).setOnClickListener(v->{
            if(pass.length()<12){pass.setError("At least 12 characters");return;}
            char[] secret=new char[pass.length()];pass.getText().getChars(0,pass.length(),secret,0);pass.getText().clear();d.dismiss();
            m.toast("Checking library…");
            int[] left=new int[1];
            mail.run(()->{
                try{
                    if(code==92){
                        try(OutputStream out=m.getContentResolver().openOutputStream(uri,"wt")){left[0]=mail.vault.backup(out,secret);}
                        catch(Exception failed){
                            // Half a backup looks like a whole one in the file list.
                            try{android.provider.DocumentsContract.deleteDocument(m.getContentResolver(),uri);}catch(Exception kept){}
                            throw failed;
                        }
                        return null;
                    }
                    try(InputStream in=m.getContentResolver().openInputStream(uri)){return mail.snapshot(mail.vault.restore(in,secret));}
                }finally{Arrays.fill(secret,'\0');}
            },c->{if(c!=null)mail.publish(c,true);m.toast(code!=92?"Library restored":left[0]==0?"Encrypted backup written":
                "Backup written without "+left[0]+(left[0]==1?" damaged recording":" damaged recordings"));},
                ()->m.toast(code==92?"No backup was written. Run Verify recordings and check free space.":
                    "Operation failed. Check file, storage and passphrase."));
        });
    }
}

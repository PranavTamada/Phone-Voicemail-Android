package app.iris;

import android.content.*;
import app.iris.core.audio.Wave;
import app.iris.data.Vault;
import app.iris.domain.Catalog;
import app.iris.domain.Catalog.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;

/** One-time upgrade. Only remove a source after reading back its authenticated replacement. */
final class LegacyMail {
    private static final String ANNOUNCEMENT="__iris_public_announcement__";
    static List<File> candidates(Context m){
        List<File> result=new ArrayList<>();
        File[] old=m.getFilesDir().listFiles();
        if(old!=null)Collections.addAll(result,old);
        File[] replies=m.getNoBackupFilesDir().listFiles(f->ReplyFiles.legacy(f.getName()));
        if(replies!=null)Collections.addAll(result,replies);
        result.removeIf(f->!Files.isRegularFile(f.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS));
        return result;
    }
    static String migrate(Context m,Catalog c,Vault vault) throws Exception {
        Map<String,String> names=new HashMap<>();
        Rules r=new Rules(m);
        for(String s:Rules.keys(r.statuses)) names.put("voice-"+Rules.hash(s)+".wav",s);
        names.put("voice-"+Rules.hash(ANNOUNCEMENT)+".wav","Announcement");
        SharedPreferences prefs=m.getSharedPreferences("iris",0);
        int pending=0;
        for(File file:candidates(m)) {
            String k=file.getName();
            boolean greeting=names.containsKey(k);
            boolean reply=ReplyFiles.legacy(k);
            if(!greeting && !reply && !k.matches("b[0-9a-f]{32}|i[0-9]{13}"))continue;
            if(prefs.getBoolean("hide"+k,false))continue;
            String token=Rules.hash((file.getParentFile().equals(m.getNoBackupFilesDir())?"lab/":"old/")+k);
            if(c.migrated.contains(token)){
                // An earlier commit may have completed before cleanup. Never delete a changed source.
                pending++;continue;
            }
            byte[] data;
            try {
                if(file.length()>Wave.MAX_BYTES)throw new IOException();
                data=Files.readAllBytes(file.toPath());
                if(reply)ReplyFiles.validate(data);else Wave.rate(data);
            } catch(IOException badFormat) {
                // Keep an unsupported original intact. Never delete a lossy transcode.
                pending++;continue;
            }
            String id=vault.store(data);
            if(!Arrays.equals(data,vault.audio(id)))throw new IOException();
            if(greeting) {
                Greeting g=new Greeting();g.name=names.get(k);g.legacy=Rules.hash(g.name);
                g.replace(id,Wave.millis(data));c.greetings.put(g.id,g);
            } else {
                Message msg=new Message();msg.audio=id;msg.duration=Wave.millis(data);
                msg.label="Earlier recording";msg.date=file.lastModified();
                String who=reply?"":prefs.getString(k,"");
                if(k.startsWith("b"))try {
                    JSONObject meta=new JSONObject(prefs.getString("mail-"+k.substring(1),"{}"));
                    who=meta.optString("caller");msg.date=meta.optLong("date",msg.date);
                }catch(Exception ignored){}
                msg.contact=who.matches("[+]?[0-9]{2,18}")?who:"";
                msg.favorite=prefs.getBoolean("saved"+k,false);msg.read=prefs.getBoolean("read"+k,false);
                c.messages.put(msg.id,msg);
            }
            c.migrated.add(token);vault.commit(c);
            Catalog verified=vault.load();
            if(!verified.migrated.contains(token) || !verified.audio().contains(id))throw new IOException();
            if(!file.delete())pending++;
            else if(!reply){
                Set<String> old=new HashSet<>(prefs.getStringSet("imports",Collections.emptySet()));
                old.remove(k);
                SharedPreferences.Editor edit=prefs.edit().putStringSet("imports",old)
                    .remove(k).remove("read"+k).remove("saved"+k);
                if(k.startsWith("b"))edit.remove("mail-"+k.substring(1));
                edit.apply();
            }
        }
        return pending==0?"":pending+" earlier files remain in private storage. Keep the originals until migration is complete.";
    }
}

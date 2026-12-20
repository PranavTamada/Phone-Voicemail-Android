package app.iris;

import android.content.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

final class Mailbox {
    static final java.util.concurrent.ExecutorService queue=java.util.concurrent.Executors.newSingleThreadExecutor();
    final Main main;
    final SharedPreferences prefs;
    final String url,token,config;
    Mailbox(Main m){
        main=m;prefs=m.prefs;url=prefs.getString("url","");token=prefs.getString("token","");config=prefs.getString("config","");
    }
    static boolean valid(String url){
        try{
            URI u=URI.create(url);
            return (u.getScheme().equals("https")||url.equals("http://127.0.0.1:8787"))&&u.getHost()!=null&&
                u.getUserInfo()==null&&u.getQuery()==null&&u.getFragment()==null&&u.getPath().isEmpty();
        }catch(Exception e){return false;}
    }
    byte[] request(String route,byte[] body)throws Exception{
        if(!valid(url))throw new IOException();
        HttpURLConnection c=(HttpURLConnection)new URL(url+route).openConnection();
        try{
            c.setConnectTimeout(7000);c.setReadTimeout(18000);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){
                c.setRequestMethod("PUT");c.setDoOutput(true);c.setFixedLengthStreamingMode(body.length);
                c.setRequestProperty("Content-Type",route.equals("/rules")?"application/json":"audio/wav");
                try(OutputStream o=c.getOutputStream()){o.write(body);}
            }
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;
                while((n=in.read(buf))!=-1){if(out.size()+n>8000000)throw new IOException();out.write(buf,0,n);}
                return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    void download(){run(true,false);}
    void sync(boolean fetch){run(fetch,true);}
    void run(boolean fetch,boolean publish){
        if(url.isEmpty())return;
        if(fetch)main.updateSync("Syncing mailbox…");
        queue.execute(()->{
            try{
                if(!url.equals(prefs.getString("url","")))return;
                if(publish){
                boolean announcement=new JSONObject(config).optBoolean("greetingOnly");
                if(announcement){
                    try{
                        if(!new JSONObject(new String(request("/capabilities",null),StandardCharsets.UTF_8)).optBoolean("greetingOnly"))throw new IOException();
                    }catch(Exception unsupported){
                        main.runOnUiThread(()->{
                            if(fetch)main.updateSync("Greeting only is not confirmed.");
                            main.toast("Update or reconnect the Iris server. Previous call settings may still be active.");
                        });
                        return;
                    }
                }
                for(String hash:prefs.getStringSet("voices",Collections.emptySet())){
                    File f=new File(main.getFilesDir(),"voice-"+hash+".wav");
                    request("/voice/"+hash,f.exists()?java.nio.file.Files.readAllBytes(f.toPath()):new byte[0]);
                }
                byte[] reply=request("/rules",config.getBytes(StandardCharsets.UTF_8));
                if(announcement&&!new JSONObject(new String(reply,StandardCharsets.UTF_8)).optBoolean("greetingOnly"))throw new IOException();
                if(config.equals(prefs.getString("config",""))&&url.equals(prefs.getString("url","")))
                    prefs.edit().putBoolean("dirty",false).putLong("sent",System.currentTimeMillis()).apply();
                }
                if(fetch){
                    JSONArray list=new JSONArray(new String(request("/messages",null),StandardCharsets.UTF_8));
                    for(int i=0;i<list.length();i++){
                        JSONObject entry=list.getJSONObject(i);if(url.startsWith("http://127."))entry.put("test",true);String id=entry.getString("id");
                        if(!id.matches("[0-9a-f]{32}")||prefs.getBoolean("hideb"+id,false))continue;
                        File f=new File(main.getFilesDir(),"b"+id);
                        if(!f.exists()){
                            byte[] data=request("/audio/"+id,null);
                            File tmp=File.createTempFile("mail",".part",main.getFilesDir());
                            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);}
                            if(!tmp.renameTo(f))throw new IOException();
                        }
                        prefs.edit().putString("mail-"+id,entry.toString()).apply();
                    }
                }
                main.runOnUiThread(()->{
                    if(main.isDestroyed())return;
                    if(fetch){main.syncLabel="";main.load();main.selected=null;if(publish)main.toast("Mailbox synced");}
                    if(main.tab==3||(fetch&&main.tab==0&&main.player==null))main.render();
                });
            }catch(Exception e){
                if(fetch)main.updateSync("Mailbox unavailable. Check pairing and try again.");
                main.runOnUiThread(()->main.toast("Sync failed. Check your server and pairing key. Tap Sync to retry."));
            }
        });
    }
    static void load(Main main){
        for(String k:main.prefs.getAll().keySet())if(k.startsWith("mail-")){
            try{
                JSONObject j=new JSONObject(main.prefs.getString(k,""));String key="b"+j.getString("id");
                File f=new File(main.getFilesDir(),key);
                if(main.prefs.getBoolean("hide"+key,false)||!f.exists())continue;
                String body=j.optString("transcript");
                if(body.isEmpty())body="Voice message · "+j.optString("status");
                if(!j.optString("summary").isEmpty())body=j.optString("summary")+"\n"+body;
                main.messages.add(new Main.Message(key,main.lookup(j.getString("caller")),body,j.getLong("date"),android.net.Uri.fromFile(f),j.getInt("seconds")));
            }catch(Exception ignored){}
        }
    }
}


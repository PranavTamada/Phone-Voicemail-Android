package app.iris;

import app.iris.domain.Session;
import android.app.*;
import android.telecom.Call;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.util.ReflectionHelpers;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.os.Looper;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(shadows={IrisViews.Line.class},sdk={34,35}, qualifiers="w390dp-h844dp-xxhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class IrisViews {
    @Implements(Call.class)
    public static class Line {
        int state=Call.STATE_RINGING,answered,rejected,disconnected;
        /** Telecom has been asked to answer and has not done it yet. */
        boolean slow;
        Call.Details details;
        @Implementation protected Call.Details getDetails(){return details;}
        @Implementation protected int getState(){return state;}
        Call parent;int split,held;
        final java.util.List<Call> children=new java.util.ArrayList<>(),mergeable=new java.util.ArrayList<>();
        @Implementation protected Call getParent(){return parent;}
        @Implementation protected java.util.List<Call> getChildren(){return children;}
        @Implementation protected java.util.List<Call> getConferenceableCalls(){return mergeable;}
        @Implementation protected void splitFromConference(){split++;}
        @Implementation protected void hold(){held++;state=Call.STATE_HOLDING;}
        @Implementation protected void answer(int video){answered++;if(!slow)state=Call.STATE_ACTIVE;}
        @Implementation protected void reject(boolean message,String text){rejected++;state=Call.STATE_DISCONNECTED;}
        @Implementation protected void disconnect(){disconnected++;state=Call.STATE_DISCONNECTED;}
        int resumed;
        @Implementation protected void unhold(){resumed++;state=Call.STATE_ACTIVE;}
        PhoneAccountHandle picked;boolean defaulted;
        @Implementation protected void phoneAccountSelected(PhoneAccountHandle account,boolean setDefault){
            picked=account;defaulted=setDefault;
        }
        @Implementation protected void registerCallback(Call.Callback callback){}
        @Implementation protected void unregisterCallback(Call.Callback callback){}
    }
    static Line incoming(){
        Calls service=Robolectric.buildService(Calls.class).create().get();
        Call call=Shadow.newInstanceOf(Call.class);
        Line line=Shadow.extract(call);
        line.details=Shadow.newInstanceOf(Call.Details.class);
        ReflectionHelpers.setField(line.details,"mCallDirection",Call.Details.DIRECTION_INCOMING);
        ReflectionHelpers.setField(line.details,"mAccountHandle",new PhoneAccountHandle(new ComponentName(service,Calls.class),"fixture"));
        ReflectionHelpers.setField(line.details,"mHandlePresentation",TelecomManager.PRESENTATION_ALLOWED);
        ReflectionHelpers.setField(line.details,"mHandle",android.net.Uri.parse("tel:00000"));
        service.onCallAdded(call);
        return line;
    }
    @After public void resetCalls(){
        Calls.service=null;Calls.current=null;Calls.screen=null;Calls.session="";
    }
    static void flush() throws Exception {
        MailStore.IO.submit(()->{}).get(8,java.util.concurrent.TimeUnit.SECONDS);
        // The worker still counts as busy for a moment after its last job, and Iris then says "wait".
        for(int i=0;i<200 && MailStore.IO.getActiveCount()>0;i++)Thread.sleep(1);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    static void advance(long ms) throws Exception {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));flush();
    }
    static void selectRow(AlertDialog dialog,int index) throws Exception {
        ListView list=dialog.getListView();
        View v=list.getAdapter().getView(index,null,list);
        assertTrue(list.performItemClick(v,index,index));flush();flush();
    }
    static java.util.List<String> labels(AlertDialog dialog){
        android.widget.ListAdapter rows=dialog.getListView().getAdapter();
        java.util.List<String> result=new java.util.ArrayList<>();
        for(int i=0;i<rows.getCount();i++)result.add(String.valueOf(rows.getItem(i)));
        return result;
    }
    static void snapshot(View view,String name,View... dialogs) throws Exception {
        int w=view.getResources().getDisplayMetrics().widthPixels;
        int h=view.getResources().getDisplayMetrics().heightPixels;
        view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        view.layout(0,0,w,h);
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas=new android.graphics.Canvas(bitmap);
        view.draw(canvas);
        for(View dialog:dialogs){
            int width=w-view.getResources().getDisplayMetrics().densityDpi/5;
            dialog.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.AT_MOST));
            int height=dialog.getMeasuredHeight();
            dialog.layout(0,0,width,height);
            canvas.drawColor(0x99000000);
            canvas.save();canvas.translate((w-width)/2f,(h-height)/2f);dialog.draw(canvas);canvas.restore();
        }
        try(java.io.FileOutputStream out=new java.io.FileOutputStream("build/"+name+".png")){
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers="w390dp-h844dp-xhdpi")
    public void savedInboxAndContact() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).apply();
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            // Robolectric has no hardware Keystore. Substitute a key only in this test.
            LocalMail mail=m.mail;
            mail.vault=new app.iris.data.Vault(new java.io.File(m.getCacheDir(),"fixture"),
                javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            mail.ready=true;mail.failed=false;mail.publish(mail.vault.load(),true);
            String caller="fixture";
            m.prefs.edit().putStringSet("people",java.util.Collections.singleton(caller)).putString("name"+caller,"Test caller").apply();
            mail.greetings.show();assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            byte[] wav=app.iris.core.audio.Wave.finish(new byte[96044],96044,16000);
            java.nio.ShortBuffer samples=java.nio.ByteBuffer.wrap(wav,44,96000)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            for(int i=0;i<150;i++)samples.put(app.iris.domain.Simulation.tone(i));
            try(app.iris.data.PcmFile.Writer w=mail.vault.create(16000)){
                w.bytes(wav,44,wav.length-44);
                mail.greetings.store("Quiet hours",null,"",w.finish(w.frames()));flush();
            }
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            String key=mail.data.greetings.keySet().iterator().next();
            mail.update(c->{
                c.greetings.get(key).disclosed=true;
                app.iris.domain.Catalog.Rule rule=new app.iris.domain.Catalog.Rule();
                rule.contact=caller;rule.greeting=key;c.rules.add(rule);
            },null);flush();
            mail.greetings.show();
            java.util.List<String> menu=labels(ShadowAlertDialog.getLatestAlertDialog());
            assertEquals("＋  Record a greeting",menu.get(0));
            assertEquals("More",menu.get(menu.size()-1));
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),menu.size()-1);
            assertTrue(labels(ShadowAlertDialog.getLatestAlertDialog()).contains("What will they hear?"));
            assertTrue(labels(ShadowAlertDialog.getLatestAlertDialog()).contains("Other greeting for unsaved numbers · The same"));
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            mail.greetings.edit(key);
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),5);
            assertTrue(labels(ShadowAlertDialog.getLatestAlertDialog()).contains("Export greeting as WAV"));
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            mail.rules.preview(caller);
            ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();flush();
            AlertDialog preview=ShadowAlertDialog.getLatestAlertDialog();
            assertEquals("Done",preview.getButton(-1).getText().toString());
            preview.dismiss();
            assertNull(find(m.stage,"Simulate"));
            // Rare things are out of the way: one tap on More, or Settings.
            assertNull(find(m.stage,"Schedules"));assertNull(find(m.stage,"Import voice message"));
            String messageId=app.iris.domain.Catalog.id();
            mail.message(caller,"Voicemail",wav,messageId,()->mail.inbox.open("l"+messageId),()->fail("storage"));flush();
            assertEquals(1,m.messages.size());
            assertEquals(caller,m.selected.id);
            assertNotNull(find(m.page,"Play voicemail"));
            snapshot(m.stage,"Iris-Inbox");
            InboxItem open=m.selected;
            android.widget.SeekBar bar=(android.widget.SeekBar)seekBar(m.page);
            click(m.page,"+10 s");assertEquals(1000,bar.getProgress());
            click(m.page,"−10 s");assertEquals(0,bar.getProgress());
            if(m.callable(open)){
                click(m.page,"Text");
                android.content.Intent text=Shadows.shadowOf(m).getNextStartedActivity();
                assertEquals(android.content.Intent.ACTION_SENDTO,text.getAction());
                assertEquals("smsto",text.getData().getScheme());
                assertNotNull(find(m.page,"Call"));
            }else assertNull(find(m.page,"Text"));
            // One message is always open, so a second row shows how a closed, unplayed one reads.
            InboxItem closed=new InboxItem("lsecond",open.id,open.body,open.date,null,open.duration);
            closed.local=open.local;
            m.messages.add(closed);m.render();
            assertNotNull(find(m.page,"New · Voicemail"));
            m.messages.remove(closed);m.render();
            byte[] audio=mail.vault.audio(m.selected.local.audio);
            String greeting=mail.data.greetings.get(key).audio;
            try(app.iris.data.PcmFile.Source src=mail.vault.source(greeting)){
                byte[] out=new byte[audio.length-44];
                assertEquals(out.length,src.read(0,out,0,out.length));
                assertArrayEquals(java.util.Arrays.copyOfRange(audio,44,audio.length),out);
                assertEquals(-1,src.read(out.length,out,0,1));
            }
            mail.playback.preview(greeting);flush();
            AlertDialog local=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(local.isShowing());
            assertNotNull(find(local.getWindow().getDecorView(),"Play"));
            local.dismiss();
            click(m.page,"Play voicemail");flush();
            assertNull("No private endpoint in this test",m.mail.playback.player);
            assertFalse(m.read(m.selected));
            String id=m.selected.local.id;
            m.tab=1;m.detail=caller;m.render();
            assertNotNull(find(m.page,"Unread · Voicemail"));
            assertSame(m.selected.local,mail.data.inbox(caller,false).get(0));
            snapshot(m.stage,"Iris-Contact");
            mail.inbox.trash(java.util.Collections.singleton(id));
            ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();flush();flush();
            assertTrue(mail.data.inbox(caller,false).isEmpty());
            assertEquals(1,mail.data.inbox(null,true).size());
            mail.inbox.restore(java.util.Collections.singleton(id));flush();
            assertEquals(id,mail.data.inbox(caller,false).get(0).id);
            mail.inbox.options(mail.data.messages.get(id));
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),2);
            assertTrue(mail.data.messages.get(id).favorite);
            mail.inbox.options(mail.data.messages.get(id));
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),3);
            assertTrue(mail.data.messages.get(id).pinned);
            mail.inbox.options(mail.data.messages.get(id));
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),7);
            assertEquals("Export",ShadowAlertDialog.getLatestAlertDialog().getButton(-1).getText().toString());
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            mail.settings.show();
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),4);
            assertFalse(mail.data.full);assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            host.pause();
            host.resume();
            flush();
            assertEquals(1,m.messages.size());
            mail.inbox.menu();selectRow(ShadowAlertDialog.getLatestAlertDialog(),5);
            assertEquals("Choose WAV",ShadowAlertDialog.getLatestAlertDialog().getButton(-1).getText().toString());
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            android.net.Uri uri=android.net.Uri.parse("content://fixture/iris.wav");
            Shadows.shadowOf(m.getContentResolver()).registerInputStream(uri,new java.io.ByteArrayInputStream(audio));
            m.onActivityResult(94,Activity.RESULT_OK,new Intent().setData(uri));flush();flush();
            assertEquals(2,mail.data.messages.size());
            assertEquals("",m.selected.local.contact);
            java.io.ByteArrayOutputStream copy=new java.io.ByteArrayOutputStream();
            mail.vault.export(m.selected.local.audio,copy);assertArrayEquals(audio,copy.toByteArray());
            assertEquals(1,mail.data.inbox(caller,false).size());
        }
    }
    @Test public void missingKeystoreStillAllowsNavigation() throws Exception {
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            assertFalse(m.mail.ready);
            assertNotNull(find(m.page,"Private library unavailable"));
            click(m.dock,"Keypad");assertEquals(2,m.tab);
            click(m.dock,"Calls");assertEquals(4,m.tab);
            assertTrue((m.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            m.prefs.edit().putBoolean("privateLock",true).apply();
            m.mail.lock.cover();assertEquals(View.INVISIBLE,m.stage.getVisibility());
            assertFalse(m.mail.lock.open);
        }
    }
    @Test public void capabilitySnapshotDoesNotPersistAuthorization(){
        android.content.Context context=org.robolectric.RuntimeEnvironment.getApplication();
        Capabilities a=Capabilities.inspect(context);
        a.tx=Capabilities.State.DEVELOPER_TEST;
        Capabilities fresh=Capabilities.inspect(context);
        assertEquals(Capabilities.State.SYSTEM_AUTHORIZATION,fresh.tx);
        assertFalse(fresh.rx==Capabilities.State.DEVELOPER_TEST);
        for(int hz:new int[]{8000,16000,24000,32000,44100,48000})assertTrue(fresh.rates.contains(hz+" Hz"));
        assertFalse(fresh.report().contains("fixture"));
    }
    @Test public void privateRouteFilter(){
        assertFalse(PrivatePlayback.privateDevice(null));
        android.media.AudioDeviceInfo speaker=AudioDeviceInfoBuilder.newBuilder()
            .setType(android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build();
        android.media.AudioDeviceInfo buds=AudioDeviceInfoBuilder.newBuilder()
            .setType(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build();
        assertFalse(PrivatePlayback.privateDevice(speaker));assertTrue(PrivatePlayback.privateDevice(buds));
        assertTrue(PcmPlayer.allowed(buds,true));assertTrue(PcmPlayer.allowed(speaker,true));
        assertFalse(PcmPlayer.allowed(speaker,false));assertFalse(PcmPlayer.allowed(null,true));
    }
    /** Robolectric devices have no ID or direction. Real devices have both, and playback checks them. */
    @Implements(android.media.AudioDeviceInfo.class)
    public static class Output {
        @RealObject android.media.AudioDeviceInfo real;
        int id,type;
        @Implementation protected int getId(){return id;}
        @Implementation protected int getType(){return type;}
        @Implementation protected boolean isSink(){return true;}
        @Implementation protected CharSequence getProductName(){return "Fixture";}
    }
    static android.media.AudioDeviceInfo device(int id,int type){
        android.media.AudioDeviceInfo info=AudioDeviceInfoBuilder.newBuilder().setType(type).build();
        Output shadow=Shadow.extract(info);shadow.id=id;shadow.type=type;
        return info;
    }
    static void outputs(Main m,android.media.AudioDeviceInfo... devices){
        Shadows.shadowOf(m.getSystemService(android.media.AudioManager.class)).setOutputDevices(java.util.Arrays.asList(devices));
    }
    /** A digest of every audio file in a library. The catalog may change, since a message is marked as played. */
    static String digest(java.nio.file.Path folder)throws Exception{
        java.security.MessageDigest sum=java.security.MessageDigest.getInstance("SHA-256");
        try(java.util.stream.Stream<java.nio.file.Path> files=java.nio.file.Files.walk(folder)){
            for(java.nio.file.Path p:(Iterable<java.nio.file.Path>)files.filter(java.nio.file.Files::isRegularFile)
                .filter(p->p.toFile().length()>90000).sorted()::iterator){
                sum.update(p.toString().getBytes("UTF-8"));sum.update(java.nio.file.Files.readAllBytes(p));
            }
        }
        return new java.math.BigInteger(1,sum.digest()).toString(16);
    }
    /** Runs the player thread until it stops or real audio reaches the track. */
    static void listen(Main m,java.util.concurrent.atomic.AtomicBoolean heard)throws Exception{
        for(int i=0;i<400 && m.mail.playback.pcm.playing() && !heard.get();i++){
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20));Thread.sleep(5);
        }
    }
    @Test @Config(shadows={Output.class}) public void messagesUseTheEarpieceUntilTheOwnerTurnsSpeakerOn()throws Exception{
        android.media.AudioDeviceInfo speaker=device(2,android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
        android.media.AudioDeviceInfo ear=device(3,android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE);
        android.media.AudioDeviceInfo wired=device(4,android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET);
        android.media.AudioDeviceInfo buds=device(5,android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP);
        java.util.concurrent.atomic.AtomicBoolean heard=new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicInteger top=new java.util.concurrent.atomic.AtomicInteger();
        ShadowAudioTrack.OnAudioDataWrittenListener spy=(track,data,format)->{
            boolean sound=false;
            for(int i=0;i+1<data.length;i+=2){
                int v=Math.abs((data[i]&255)|(data[i+1]<<8));
                if(v!=0){sound=true;top.accumulateAndGet(v,Math::max);}
            }
            // Told only once the whole write is measured, as the test reads top right after it.
            if(sound)heard.set(true);
            // The simulated track swallows audio at once. Without this the message ends before Speaker is tapped.
            if(sound)java.util.concurrent.locks.LockSupport.parkNanos(20_000_000);
        };
        ShadowAudioTrack.addAudioDataListener(spy);
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            LocalMail mail=m.mail;
            mail.vault=new app.iris.data.Vault(new java.io.File(m.getCacheDir(),"earpiece"),
                javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            mail.ready=true;mail.failed=false;mail.publish(mail.vault.load(),true);
            byte[] wav=app.iris.core.audio.Wave.finish(new byte[960044],960044,16000);
            java.util.Arrays.fill(wav,44,wav.length,(byte)5);
            String id=app.iris.domain.Catalog.id();
            mail.message("","Voicemail",wav,id,()->mail.inbox.open("l"+id),()->fail("storage"));flush();
            ListenChoice playback=mail.playback;

            java.nio.file.Path store=new java.io.File(m.getCacheDir(),"earpiece").toPath();
            String before=digest(store);

            // The loudspeaker is not a fallback.
            outputs(m,speaker);click(m.page,"Play voicemail");
            assertFalse(playback.pcm.playing());assertFalse(playback.loud);

            // The earpiece plays at once, without a headset or a question. Android routes to the
            // loudspeaker anyway: only silence may have been written.
            outputs(m,speaker,ear);
            ShadowAudioTrack.setRoutedDevice(speaker);
            click(m.page,"Play voicemail");assertTrue(playback.pcm.playing());
            listen(m,heard);
            assertFalse("audio reached the loudspeaker",heard.get());assertFalse(playback.pcm.playing());
            assertFalse(m.read(m.selected));
            ShadowAudioTrack.setRoutedDevice(ear);
            click(m.page,"Play voicemail");
            assertNotNull(find(m.page,"Plays in the earpiece. Hold the phone to your ear"));
            listen(m,heard);assertTrue(heard.get());
            assertTrue("a quiet recording is raised, was 1285, now "+top.get(),top.get()>2500 && top.get()<=29001);

            // Speaker during playback moves the same message there, and back.
            // The output changes after the tap, or the earpiece playback would see it and stop by itself.
            click(m.page,"Speaker off");assertTrue(playback.pcm.playing());assertTrue(playback.loud);
            heard.set(false);ShadowAudioTrack.setRoutedDevice(speaker);
            listen(m,heard);assertTrue(heard.get());
            click(m.page,"Speaker on");assertFalse(playback.loud);
            // The old track is stopped by now, so anything heard from here comes from the new one.
            heard.set(false);
            listen(m,heard);assertFalse("the loudspeaker played after Speaker was turned off",heard.get());
            playback.stop();flush();
            assertEquals("saved files are unchanged",before,digest(store));

            // One headset wins without a question. Two are ambiguous, so the earpiece is used.
            android.media.AudioDeviceInfo[] picked=new android.media.AudioDeviceInfo[1];
            outputs(m,speaker,ear,wired);playback.output(d->picked[0]=d);assertSame(wired,picked[0]);
            outputs(m,speaker,ear,wired,buds);playback.output(d->picked[0]=d);assertSame(ear,picked[0]);
            // Speaker is remembered after leaving Iris, but a headset connected since then stays private.
            outputs(m,speaker,ear,wired);playback.speaker(true);
            playback.output(d->picked[0]=d);assertSame(speaker,picked[0]);
            host.pause();assertFalse(playback.loud);host.resume();flush();
            playback.output(d->picked[0]=d);assertSame(wired,picked[0]);assertFalse(playback.loud);
            outputs(m,speaker,ear);playback.output(d->picked[0]=d);assertSame(speaker,picked[0]);
            playback.speaker(false);playback.output(d->picked[0]=d);assertSame(ear,picked[0]);
            // Lock and call checks stay in force for the earpiece.
            m.mail.lock.open=false;assertFalse(playback.safe());m.mail.lock.open=true;
            Shadows.shadowOf(m.getSystemService(android.app.KeyguardManager.class)).setIsDeviceLocked(true);
            assertFalse(playback.safe());
        }finally{ShadowAudioTrack.removeAudioDataListener(spy);ShadowAudioTrack.setRoutedDevice(null);}
        for(android.media.AudioDeviceInfo other:new android.media.AudioDeviceInfo[]{speaker,
            device(6,android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE),device(7,android.media.AudioDeviceInfo.TYPE_HDMI)}){
            assertFalse(PcmPlayer.allowed(other,false));assertFalse(PrivatePlayback.earpiece(other));
        }
    }
    /** A documents provider with one file. */
    public static class Files extends android.content.ContentProvider {
        static java.io.File file;
        static boolean full;
        @Override public boolean onCreate(){return true;}
        @Override public android.os.ParcelFileDescriptor openFile(android.net.Uri uri,String mode)throws java.io.FileNotFoundException{
            if(full)mode="r";
            return android.os.ParcelFileDescriptor.open(file,android.os.ParcelFileDescriptor.parseMode(mode));
        }
        @Override public android.os.Bundle call(String method,String arg,android.os.Bundle extras){
            if("android:deleteDocument".equals(method))file.delete();
            return new android.os.Bundle();
        }
        @Override public String getType(android.net.Uri uri){return null;}
        @Override public android.database.Cursor query(android.net.Uri u,String[] p,String s,String[] a,String o){return null;}
        @Override public android.net.Uri insert(android.net.Uri u,android.content.ContentValues v){return null;}
        @Override public int delete(android.net.Uri u,String s,String[] a){return 0;}
        @Override public int update(android.net.Uri u,android.content.ContentValues v,String s,String[] a){return 0;}
    }
    /** One damaged message must not cost the owner every other one. A failed write must not leave half a file. */
    @Test public void failedBackupLeavesNoFile()throws Exception{
        Robolectric.setupContentProvider(Files.class,"files.test");
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            java.io.File folder=new java.io.File(m.getCacheDir(),"backup");
            m.mail.vault=new app.iris.data.Vault(folder,javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            m.mail.ready=true;m.mail.failed=false;m.mail.publish(m.mail.vault.load(),true);
            m.mail.message("","Voicemail",app.iris.core.audio.Wave.finish(new byte[96044],96044,16000),app.iris.domain.Catalog.id(),
                ()->{},()->fail("storage"));flush();
            Files.file=new java.io.File(m.getCacheDir(),"Iris-backup.iris");
            backup(m);
            assertEquals("Encrypted backup written",ShadowToast.getTextOfLatestToast());
            assertTrue("a good backup stays",Files.file.length()>90000);
            for(java.io.File audio:folder.listFiles())if(audio.length()>90000)
                try(java.io.RandomAccessFile cut=new java.io.RandomAccessFile(audio,"rw")){cut.setLength(50000);}
            backup(m);
            assertTrue(ShadowToast.getTextOfLatestToast(),ShadowToast.getTextOfLatestToast().startsWith("Backup written without 1 damaged"));
            assertTrue(Files.file.exists());
            Files.full=true;
            try{backup(m);}finally{Files.full=false;}
            assertFalse("half a backup was left",Files.file.exists());
            assertTrue(ShadowToast.getTextOfLatestToast().startsWith("No backup was written"));
        }
    }
    private static void backup(Main m)throws Exception{
        m.mail.settings.document(92,android.net.Uri.parse("content://files.test/document/one"));
        AlertDialog dialog=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        java.util.List<View> all=new java.util.ArrayList<>();all.add(dialog.getWindow().getDecorView());
        for(int i=0;i<all.size();i++){
            View v=all.get(i);
            if(v instanceof EditText)((EditText)v).setText("synthetic-pass-123");
            if(v instanceof ViewGroup)for(int k=0;k<((ViewGroup)v).getChildCount();k++)all.add(((ViewGroup)v).getChildAt(k));
        }
        dialog.getButton(-1).performClick();flush();flush();
    }
    @Test public void damagedMessageNoticeCanBeHidden()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            m.mail.vault=new app.iris.data.Vault(new java.io.File(m.getCacheDir(),"damaged"),
                javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            m.mail.ready=true;m.mail.failed=false;m.mail.publish(m.mail.vault.load(),true);
            assertNull(find(m.page,"Damaged message set aside"));
            m.mail.held=1;m.render();
            click(m.page,"Damaged message set aside");
            ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertNull(find(m.page,"Damaged message set aside"));
            m.mail.held=2;m.render();assertNotNull("a new one shows again",find(m.page,"Damaged message set aside"));
        }
    }
  public static class DownloadStore extends ContentProvider {
      java.io.File target;boolean deny,deleted,ready,pending;
      @Override public boolean onCreate(){return true;}
      @Override public String getType(android.net.Uri u){return "audio/wav";}
      @Override public android.database.Cursor query(android.net.Uri u,String[] p,String s,String[] a,String sort){return null;}
      @Override public android.net.Uri insert(android.net.Uri u,ContentValues v){
          assertEquals(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,u);
          assertEquals("Download/Iris/",v.getAsString(android.provider.MediaStore.MediaColumns.RELATIVE_PATH));
          assertEquals("audio/wav",v.getAsString(android.provider.MediaStore.MediaColumns.MIME_TYPE));
          assertEquals(Integer.valueOf(1),v.getAsInteger(android.provider.MediaStore.MediaColumns.IS_PENDING));
          pending=true;
          return ContentUris.withAppendedId(u,55);
      }
      @Override public android.os.ParcelFileDescriptor openFile(android.net.Uri u,String m)throws java.io.FileNotFoundException{
          assertTrue(pending);
          return android.os.ParcelFileDescriptor.open(target,android.os.ParcelFileDescriptor.MODE_READ_WRITE|android.os.ParcelFileDescriptor.MODE_CREATE|android.os.ParcelFileDescriptor.MODE_TRUNCATE);
      }
      @Override public int update(android.net.Uri u,ContentValues data,String where,String[] args){
          assertEquals(Integer.valueOf(0),data.getAsInteger(android.provider.MediaStore.MediaColumns.IS_PENDING));
          if(deny)return 0;
          ready=true;pending=false;return 1;
      }
      @Override public int delete(android.net.Uri u,String where,String[] args){
          deleted=true;pending=false;target.delete();return 1;
      }
  }
  @Test public void downloadsPublishAndRollback() throws Exception{
      Context h=RuntimeEnvironment.getApplication();
      DownloadStore store=new DownloadStore();
      android.content.pm.ProviderInfo pi=new android.content.pm.ProviderInfo();pi.authority="media";store.attachInfo(h,pi);
      org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",store);
      app.iris.data.Vault vault=new app.iris.data.Vault(new java.io.File(h.getCacheDir(),"download-test"),
          javax.crypto.KeyGenerator.getInstance("AES").generateKey());
      app.iris.domain.Catalog c=vault.load();
      app.iris.domain.Catalog.Message msg=new app.iris.domain.Catalog.Message();
      store.target=new java.io.File(h.getCacheDir(),"export.bin");
      byte[] original=app.iris.core.audio.Wave.finish(new byte[320044],320044,16000);original[209]=42;
      try{
          msg.audio=vault.store(original);msg.duration=10000;c.messages.put(msg.id,msg);vault.commit(c);
          ReplyFiles.export(h.getContentResolver(),vault,msg.id);
          assertTrue(store.ready);assertFalse(store.pending);
          assertArrayEquals(original,java.nio.file.Files.readAllBytes(store.target.toPath()));
          assertArrayEquals(original,java.nio.file.Files.readAllBytes(store.target.toPath()));
          store.deny=true;store.ready=false;
          try{ReplyFiles.export(h.getContentResolver(),vault,msg.id);fail("must fail to publish");}catch(java.io.IOException expected){}
          assertTrue(store.deleted);assertFalse(store.pending);assertFalse(store.ready);
          assertArrayEquals(original,vault.audio(msg.audio));
      }finally{store.target.delete();}
  }
    @Test public void replyFileBounds() throws Exception {
        byte[] full=app.iris.core.audio.Wave.finish(new byte[3840044],3840044,16000);
        app.iris.data.Vault vault=new app.iris.data.Vault(java.nio.file.Files.createTempDirectory("wav").toFile(),
            javax.crypto.KeyGenerator.getInstance("AES").generateKey());
        app.iris.data.PcmFile.Item item=ReplyFiles.read(vault,new java.io.ByteArrayInputStream(full));
        assertEquals(120000,item.millis);vault.discard(item.id);
        for(byte[] invalid:new byte[][]{
            java.util.Arrays.copyOf(full,55),java.util.Arrays.copyOf(full,full.length+1),
            new byte[44]
        }){
            try{ReplyFiles.read(vault,new java.io.ByteArrayInputStream(invalid));fail("invalid reply");}
            catch(java.io.IOException expected){}
        }
    }
    @Test public void upgradeDoesNotInferCaller() throws Exception {
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            app.iris.data.Vault store=new app.iris.data.Vault(new java.io.File(m.getCacheDir(),"upgrade"),
                javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            app.iris.domain.Catalog c=store.load();
            java.io.File original=new java.io.File(m.getFilesDir(),"reply.wav");
            byte[] audio=app.iris.core.audio.Wave.finish(new byte[32044],32044,16000);
            java.nio.file.Files.write(original.toPath(),audio);
            assertEquals("",LegacyMail.migrate(m,c,store));
            assertFalse(original.exists());
            assertEquals(1,store.load().messages.size());
            assertEquals("",c.inbox(null,false).get(0).contact);
            assertArrayEquals(audio,store.audio(c.inbox(null,false).get(0).audio));
            java.io.File newer=new java.io.File(m.getNoBackupFilesDir(),"reply-"+java.util.UUID.randomUUID()+".wav");
            java.io.File legacy=new java.io.File(m.getNoBackupFilesDir(),"reply.wav");
            m.prefs.edit().putString(newer.getName(),"123").apply();
            java.nio.file.Files.write(newer.toPath(),audio);
            java.nio.file.Files.write(legacy.toPath(),new byte[]{1});
            assertFalse(LegacyMail.migrate(m,c,store).isEmpty());
            assertTrue(legacy.exists());assertFalse(newer.exists());
            java.nio.file.Files.write(legacy.toPath(),audio);
            assertEquals("",LegacyMail.migrate(m,c,store));
            assertEquals(3,store.load().messages.size());
            for(app.iris.domain.Catalog.Message row:c.messages.values())assertEquals("",row.contact);
            java.nio.file.Files.write(original.toPath(),new byte[]{1});
            assertFalse(LegacyMail.migrate(m,c,store).isEmpty());
            assertTrue(original.exists());
            assertEquals(3,store.load().messages.size());
        }
    }
    @Test @Config(qualifiers="w640dp-h320dp-land-xhdpi")
    public void compactControlsAndRecreation(){
        Line line=incoming();
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            wheelFits(p,"landscape");
            choose(p,CallWheel.UP);assertEquals(1,line.answered);host.recreate();
            assertTrue(host.get().talking);assertNotNull(find(host.get().root,"Keypad"));
        }
    }
    /** Takes a ringing choice the way TalkBack does. */
    static void choose(Phone p,int way){
        assertNotNull("no ringing circle",p.wheel);
        assertTrue(p.wheel.performAccessibilityAction(CallWheel.ACTIONS[way],null));
    }
    static void touch(Phone p,int action,float dx,float dy){
        View v=p.wheel;float dp=p.getResources().getDisplayMetrics().density;
        android.view.MotionEvent e=android.view.MotionEvent.obtain(0,0,action,v.getWidth()/2f+dx*dp,v.getHeight()/2f+dy*dp,0);
        v.dispatchTouchEvent(e);e.recycle();
    }
    static void drag(Phone p,float dx,float dy){
        CallWheel v=p.wheel;
        touch(p,0,0,0);
        for(int i=1;i<=4;i++)touch(p,2,dx*i/4,dy*i/4);
        assertSame(v,p.wheel);
        touch(p,1,dx,dy);
    }
    /** The circle is wholly on screen and none of its labels touches another part of it. */
    static void wheelFits(Phone p,String where){
        android.graphics.Rect seen=new android.graphics.Rect();
        CallWheel w=p.wheel;
        assertTrue(where,w.getGlobalVisibleRect(seen));
        assertEquals(where+" is cut off",w.getHeight(),seen.height());
        assertTrue(where+" is short",w.getHeight()>=p.dp(2*CallWheel.REACH));
        android.graphics.RectF[] parts={w.label(0),w.label(1),w.label(2),w.label(3),w.circle()};
        for(int i=0;i<parts.length;i++){
            assertTrue(where+" leaves its area "+i+" "+parts[i],new android.graphics.RectF(0,0,w.getWidth(),w.getHeight()+1).contains(parts[i]));
            for(int j=i+1;j<parts.length;j++)
                assertFalse(where+" overlaps "+i+" "+parts[i]+" "+j+" "+parts[j],android.graphics.RectF.intersects(parts[i],parts[j]));
        }
        assertFalse(w.getSystemGestureExclusionRects().isEmpty());
        assertTrue(where+" text",w.textSize>=p.dp(9));
    }
    @Test public void dragDirections(){
        assertEquals(CallWheel.UP,CallWheel.way(5,-80,72));
        assertEquals(CallWheel.DOWN,CallWheel.way(-5,80,72));
        assertEquals(CallWheel.LEFT,CallWheel.way(-80,5,72));
        assertEquals(CallWheel.RIGHT,CallWheel.way(80,-5,72));
        assertEquals("short",CallWheel.NONE,CallWheel.way(0,-71,72));
        assertEquals("diagonal",CallWheel.NONE,CallWheel.way(80,80,72));
    }
    @Test @Config(qualifiers="w360dp-h740dp-xhdpi")
    public void circleActsOnlyOnAClearRelease(){
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).commit();
        Line line=incoming();
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            for(String old:new String[]{"Answer","Decline","Decline with SMS","Send to voicemail"})assertNull(old,find(p.root,old));
            drag(p,0,-60);drag(p,0,60);drag(p,70,70);
            // Far enough, then back to the centre.
            touch(p,0,0,0);touch(p,2,0,-90);assertEquals(CallWheel.UP,p.wheel.armed);touch(p,2,0,-4);touch(p,1,0,-4);
            // The system takes the gesture.
            touch(p,0,0,0);touch(p,2,0,-90);touch(p,3,0,-90);touch(p,1,0,-90);
            // A drag that starts anywhere else, as an edge swipe does.
            touch(p,0,-150,0);touch(p,2,-20,0);touch(p,1,-20,0);
            assertFalse(p.wheel.dragging);
            // No session, so right does nothing but explain.
            drag(p,90,0);
            assertTrue(ShadowToast.getTextOfLatestToast(),ShadowToast.getTextOfLatestToast().contains("Voicemail is not running"));
            assertEquals(0,line.answered+line.rejected+line.disconnected);
            assertEquals(Call.STATE_RINGING,line.state);
            // A redraw waits for the finger.
            CallWheel before=p.wheel;
            touch(p,0,0,0);touch(p,2,0,-90);Calls.service.mail.render();
            assertSame(before,p.wheel);
            touch(p,2,0,0);touch(p,1,0,0);assertNotSame(before,p.wheel);
            assertEquals(0,line.answered);
            drag(p,0,-90);assertEquals(1,line.answered);assertEquals(0,line.rejected);
        }
        line=incoming();
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            drag(host.get(),0,90);assertEquals(1,line.rejected);assertEquals(0,line.answered);
        }
        line=incoming();
        ReflectionHelpers.setField(line.details,"mCallCapabilities",Call.Details.CAPABILITY_RESPOND_VIA_TEXT);
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();drag(p,-90,0);
            assertEquals("choosing a text is a second step",0,line.rejected);
            assertTrue(p.ringSheet.isShowing());
            p.ringSheet.getListView().performItemClick(null,1,1);
            assertEquals(1,line.rejected);assertEquals(0,line.answered);
        }
    }
    @Test public void circleOffersAllFourToTalkBack()throws Exception{
        try{
            Line line=incoming();
            try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                Phone p=host.get();
                assertEquals(java.util.Arrays.asList("Answer","Decline","Message, unavailable","Voicemail, unavailable"),spoken(p.wheel));
                assertTrue(p.wheel.getContentDescription().toString().contains("Voicemail is not running"));
                // A double tap opens the same four as a list. It never picks one itself.
                assertTrue(p.wheel.performClick());
                assertEquals(4,labels(p.ringSheet).size());
                assertEquals(0,line.answered+line.rejected);
                AlertDialog open=p.ringSheet;
                state(line,Call.STATE_DISCONNECTED);
                assertFalse("the list goes with the call",open.isShowing());
            }
            phone();ready(new Lender());
            line=incoming();headset(Calls.service);
            ReflectionHelpers.setField(line.details,"mCallCapabilities",Call.Details.CAPABILITY_RESPOND_VIA_TEXT);
            try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                assertEquals(java.util.Arrays.asList("Answer","Decline","Message","Voicemail"),spoken(host.get().wheel));
            }
        }finally{UsbTrial.live=null;}
    }
    private static java.util.List<String> spoken(CallWheel wheel){
        android.view.accessibility.AccessibilityNodeInfo info=android.view.accessibility.AccessibilityNodeInfo.obtain();
        wheel.onInitializeAccessibilityNodeInfo(info);
        java.util.List<String> out=new java.util.ArrayList<>();
        for(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction a:info.getActionList())
            for(int id:CallWheel.ACTIONS)if(a.getId()==id)out.add(a.getLabel().toString());
        return out;
    }
    /** The clickable place of a control that can be seen, or nothing. */
    private static android.graphics.Rect place(View root,String label){
        View v=find(root,label);if(v==null)return null;
        while(!v.isClickable())v=(View)v.getParent();
        for(View up=v;;up=(View)up.getParent()){if(up.getVisibility()!=View.VISIBLE)return null;if(up==root||!(up.getParent() instanceof View))break;}
        int[] at=new int[2];v.getLocationInWindow(at);
        return new android.graphics.Rect(at[0],at[1],at[0]+v.getWidth(),at[1]+v.getHeight());
    }
    /** What stays is always in the same place. What does not apply is not there. */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w360dp-h740dp-xhdpi")
    public void callControlsKeepTheirPlaces()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).commit();
        Line line=incoming();
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            java.util.Map<String,android.graphics.Rect> first=new java.util.HashMap<>();
            for(int state:new int[]{Call.STATE_DIALING,Call.STATE_ACTIVE,Call.STATE_HOLDING}){
                ReflectionHelpers.setField(line.details,"mCallCapabilities",state==Call.STATE_DIALING?0:Call.Details.CAPABILITY_HOLD);
                state(line,state);layOut(p.stage);
                for(String name:new String[]{"Mute","Keypad","Speaker, off","More","End call"}){
                    android.graphics.Rect at=place(p.root,name);
                    if(at==null)continue;
                    assertTrue(name+" is large enough",at.height()>=96);
                    android.graphics.Rect before=first.putIfAbsent(name,at);
                    if(before!=null)assertEquals(name+" in state "+state,before,at);
                }
                assertEquals("Keypad",state==Call.STATE_ACTIVE,place(p.root,"Keypad")!=null);
                assertEquals("More",state==Call.STATE_ACTIVE,place(p.root,"More")!=null);
                assertEquals("Resume",state==Call.STATE_HOLDING,place(p.root,"Resume")!=null);
                for(String none:new String[]{"Swap","Merge","Hold","Add call"})assertNull(none+" with one call",find(p.root,none));
                if(state==Call.STATE_ACTIVE)snapshot(p.stage,"Iris-InCall");
            }
            assertEquals(5,first.size());
            click(p.root,"Resume");assertEquals(1,line.resumed);
            state(line,Call.STATE_ACTIVE);
            click(p.root,"More");
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),0);
            assertEquals("Hold is under More",1,line.held);
        }
    }
    private static Line another(String number,int state){
        Call second=Shadow.newInstanceOf(Call.class);
        Line other=Shadow.extract(second);other.state=state;
        other.details=Shadow.newInstanceOf(Call.Details.class);
        ReflectionHelpers.setField(other.details,"mHandle",android.net.Uri.parse("tel:"+number));
        return other;
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w360dp-h740dp-xhdpi")
    public void twoCallsShowWhoIsTalking()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).commit();
        Line line=incoming();line.state=Call.STATE_HOLDING;Call one=Calls.current;
        Call second=Shadow.newInstanceOf(Call.class);Line other=Shadow.extract(second);
        other.state=Call.STATE_ACTIVE;other.details=another("00001",0).details;
        ReflectionHelpers.setField(line.details,"mCreationTimeMillis",1000L);
        ReflectionHelpers.setField(other.details,"mCreationTimeMillis",2000L);
        Calls.service.onCallAdded(second);
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();layOut(p.stage);snapshot(p.stage,"Iris-TwoCalls");layOut(p.stage);
            assertNotNull(find(p.root,"00000, on hold"));assertNotNull(find(p.root,"00001, talking now"));
            assertNotNull(place(p.root,"Swap"));assertNull("the network cannot merge these",find(p.root,"Merge"));
            int[] top=new int[2],below=new int[2];
            find(p.root,"00000, on hold").getLocationInWindow(top);find(p.root,"00001, talking now").getLocationInWindow(below);
            assertTrue(top[1]<below[1]);
            other.mergeable.add(one);
            line.state=Call.STATE_ACTIVE;other.state=Call.STATE_HOLDING;Calls.service.update(false);layOut(p.stage);
            int[] again=new int[2];find(p.root,"00000, talking now").getLocationInWindow(again);
            assertEquals("a swap moves nobody",top[1],again[1]);
            assertNotNull(find(p.root,"00001, on hold"));
            assertNotNull(place(p.root,"Merge"));
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w360dp-h740dp-xhdpi")
    public void conferenceShowsPeopleAndOnlyWhatTheNetworkAllows()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).commit();
        Line line=incoming();line.state=Call.STATE_ACTIVE;Call whole=Calls.current;
        Call[] people=new Call[2];Line[] lines=new Line[2];
        for(int i=0;i<2;i++){
            people[i]=Shadow.newInstanceOf(Call.class);lines[i]=Shadow.extract(people[i]);
            lines[i].state=Call.STATE_ACTIVE;lines[i].details=another("0010"+i,0).details;lines[i].parent=whole;
            line.children.add(people[i]);
        }
        ReflectionHelpers.setField(lines[0].details,"mCallCapabilities",
            Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE|Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE);
        Calls.service.update(false);
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();layOut(p.stage);snapshot(p.stage,"Iris-Conference");
            assertNotNull(find(p.root,"00100"));assertNotNull(find(p.root,"00101"));
            assertNull(find(p.root,"Talk alone with 00101"));assertNull(find(p.root,"Remove 00101"));
            click(p.root,"Talk alone with 00100");click(p.root,"Remove 00100");
            assertEquals(1,lines[0].split);assertEquals(1,lines[0].disconnected);assertEquals(0,line.disconnected);
            assertNotNull(place(p.root,"End conference"));
        }
    }
    @Test public void speakerIsOneTapUntilThereIsAHeadset()throws Exception{
        Line line=incoming();state(line,Call.STATE_ACTIVE);
        CallOutputs audio=Calls.service.outputs;
        audio.options.clear();audio.options.add(output(android.telecom.CallAudioState.ROUTE_EARPIECE));
        audio.options.add(output(android.telecom.CallAudioState.ROUTE_SPEAKER));audio.active=audio.options.get(0);
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();audio.changed();
            click(p.root,"Speaker, off");
            assertNull("no list to choose from",p.outputDialog);
            assertEquals(android.telecom.CallAudioState.ROUTE_SPEAKER,(audio.pending==null?audio.active:audio.pending).route);
            audio.pending=null;audio.active=audio.options.get(1);audio.changed();
            assertNotNull(find(p.root,"Speaker, on"));
            audio.options.add(output(android.telecom.CallAudioState.ROUTE_WIRED_HEADSET));audio.active=audio.options.get(2);audio.changed();
            assertNotNull(find(p.root,"Headset"));
            click(p.root,"Headset");
            assertTrue("with a headset there is a choice",p.outputDialog.isShowing());
        }
    }
    /** Android's own banner would lie over the circle. It must still come when the circle is not on the screen. */
    @Test public void bannerComesOnlyWithoutTheCallScreen()throws Exception{
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(android.os.PowerManager.class)).setIsInteractive(true);
        Line line=incoming();
        assertEquals("the screen gets a moment to appear","calls-shown",posted(11).getChannelId());
        assertNull(posted(11).fullScreenIntent);
        advance(1500);
        assertEquals("it did not appear","calls",posted(11).getChannelId());
        assertNotNull(posted(11).fullScreenIntent);
        assertEquals(java.util.Arrays.asList("Decline","Answer"),actions(posted(11)));
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            assertEquals("nothing covers the circle","calls-shown",posted(11).getChannelId());
            advance(3000);assertEquals("calls-shown",posted(11).getChannelId());
            host.pause();
            assertEquals("left while it rings","calls",posted(11).getChannelId());
        }
        Calls.service.onCallRemoved(Calls.current);
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(android.os.PowerManager.class)).setIsInteractive(false);
        incoming();
        assertEquals("a dark phone gets everything at once","calls",posted(11).getChannelId());
        assertNotNull(posted(11).fullScreenIntent);
    }
    private static final class Stage implements MailControl.Progress {
        boolean take,save;int taken,saved;long time=-1;String title="Getting ready…";
        public String title(){return title;}
        public long elapsed(){return time;}
        public long total(){return 0;}
        public boolean canTakeOver(){return take;}
        public boolean canSave(){return save;}
        public void takeOver(){taken++;}
        public void saveNow(){saved++;}
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w360dp-h740dp-xhdpi")
    public void voicemailButtonsNeverChangePlaces()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).commit();
        Line line=incoming();line.state=Call.STATE_ACTIVE;
        Stage stage=new Stage();int[] cancelled={0};
        ReflectionHelpers.setField(Calls.service,"mail",new Handled(Calls.service,stage,cancelled));
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();layOut(p.stage);
            android.graphics.Rect end=place(p.root,"End"),take=null;
            assertNotNull(end);assertNull(place(p.root,"Take over"));
            for(int step=0;step<2;step++){
                stage.take=true;stage.save=step==1;stage.time=1000;stage.title=step==0?"Playing your greeting":"Recording the message";
                Calls.service.mail.revision++;p.refresh();layOut(p.stage);
                assertEquals(end,place(p.root,"End"));
                android.graphics.Rect now=place(p.root,"Take over");assertNotNull(now);
                if(take!=null)assertEquals(take,now);take=now;
                assertNull("no third button",find(p.root,"Save now"));
            }
            snapshot(p.stage,"Iris-InVoicemail");
            click(p.root,"End");
            assertEquals("End keeps the message",1,stage.saved);assertEquals(0,cancelled[0]);
            click(p.root,"End");
            assertEquals("a second tap does not wait",1,cancelled[0]);assertEquals(1,stage.saved);assertEquals(0,stage.taken);
        }
    }
    /** With two calls Android reports neither as able to hold, as seen on Android 15. Swap must still be offered. */
    @Test public void swapReturnsToTheHeldCall()throws Exception{
        Line line=incoming();line.state=Call.STATE_HOLDING;
        Call second=Shadow.newInstanceOf(Call.class);
        Line other=Shadow.extract(second);other.state=Call.STATE_ACTIVE;
        other.details=Shadow.newInstanceOf(Call.Details.class);
        ReflectionHelpers.setField(other.details,"mHandle",android.net.Uri.parse("tel:00001"));
        Calls.service.onCallAdded(second);
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            assertSame(second,Calls.current);
            click(host.get().root,"Swap");
            assertEquals(1,line.resumed);assertEquals(0,other.resumed);
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w320dp-h480dp-xhdpi",fontScale=2f)
    public void hugeTextRingsWithoutOverlap()throws Exception{ringFits("small and huge text");}
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w640dp-h320dp-land-xhdpi",fontScale=2f)
    public void hugeTextRingsInLandscape()throws Exception{ringFits("landscape and huge text");}
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers="w360dp-h640dp-xhdpi",fontScale=1.3f)
    public void largeTextRingsWithoutOverlap()throws Exception{ringFits("large text");}
    private void ringFits(String where)throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0)
            .putStringSet("people",new java.util.HashSet<>(java.util.Collections.singleton("+00000")))
            .putString("name+00000","A caller with a rather long name indeed").commit();
        Line line=incoming();Calls.service.warning="Suspected spam, reported by the carrier";
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();snapshot(p.stage,"Iris-Incoming-"+where.replace(' ','-'));wheelFits(p,where);
            state(line,Call.STATE_ACTIVE);snapshot(p.stage,"Iris-InCall-"+where.replace(' ','-'));
            java.util.List<String> faults=new java.util.ArrayList<>();
            audit(p.stage,where,faults);
            android.graphics.Rect seen=new android.graphics.Rect();
            for(String name:new String[]{"Mute","Speaker, off","End call"}){
                View v=find(p.root,name);assertNotNull(name,v);
                assertTrue(name+" is off screen",v.getGlobalVisibleRect(seen));
                assertEquals(name+" is cut off",v.getHeight(),seen.height());
            }
            for(String fault:faults)assertFalse(fault,fault.contains("small"));
        }
    }
    @Test public void pinIdentityAndRejectRouteChange(){
        Line line=incoming();Calls service=Calls.service;
        android.telecom.CallEndpoint endpoint=new android.telecom.CallEndpoint("Headset",
            android.telecom.CallEndpoint.TYPE_BLUETOOTH,new android.os.ParcelUuid(java.util.UUID.randomUUID()));
        CallOutputs.Option option=CallOutputs.Modern.option(endpoint);
        service.outputs.active=option;service.outputs.options.add(option);
        CallPlan plan=new CallPlan(service,Calls.current);
        assertTrue(plan.current(service));
        service.outputs.active=CallOutputs.legacy(android.telecom.CallAudioState.ROUTE_SPEAKER);
        assertFalse(plan.current(service));
        service.outputs.active=option;
        ReflectionHelpers.setField(line.details,"mAccountHandle",new PhoneAccountHandle(new ComponentName(service,Calls.class),"other"));
        assertFalse(plan.current(service));
        ReflectionHelpers.setField(line.details,"mHandlePresentation",TelecomManager.PRESENTATION_RESTRICTED);
        assertFalse(CallPlan.eligible(Calls.current));
        assertEquals(0,line.answered);
    }
    static CallOutputs.Option output(int route){return CallOutputs.legacy(route);}
    static boolean dark(){
        android.os.PowerManager.WakeLock lock=ShadowPowerManager.getLatestWakeLock();
        return lock!=null && lock.isHeld();
    }
    static void state(Line line,int state){line.state=state;Calls.service.update(false);}
    static void route(int route){
        Calls.service.outputs.active=output(route);
        Calls.service.outputs.changed();
    }
    @Test public void proximityOnlyAtTheEar(){
        android.os.PowerManager power=RuntimeEnvironment.getApplication().getSystemService(android.os.PowerManager.class);
        Shadows.shadowOf(power).setIsWakeLockLevelSupported(android.os.PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,true);
        int ear=android.telecom.CallAudioState.ROUTE_EARPIECE;
        Line line=incoming();
        Calls service=Calls.service;
        route(ear);assertFalse("ringing",dark());
        state(line,Call.STATE_SELECT_PHONE_ACCOUNT);assertFalse("choosing a SIM",dark());
        state(line,Call.STATE_DIALING);assertTrue(dark());
        state(line,Call.STATE_ACTIVE);assertTrue(dark());
        state(line,Call.STATE_HOLDING);assertTrue(dark());
        for(int other:new int[]{android.telecom.CallAudioState.ROUTE_SPEAKER,
            android.telecom.CallAudioState.ROUTE_BLUETOOTH,android.telecom.CallAudioState.ROUTE_WIRED_HEADSET}){
            route(other);assertFalse("route "+other,dark());
            route(ear);assertTrue(dark());
        }
        service.outputs.active=null;service.outputs.changed();assertFalse("unknown output",dark());
        route(ear);assertTrue(dark());
        state(line,Call.STATE_RINGING);assertFalse(dark());
        state(line,Call.STATE_ACTIVE);assertTrue(dark());
        service.onCallRemoved(Calls.current);assertFalse("ended",dark());
        line=incoming();state(line,Call.STATE_ACTIVE);route(ear);assertTrue(dark());
        Calls.service.onDestroy();assertFalse("service closed",dark());
    }
    @Test public void proximityNeedsHardwareSupport(){
        android.os.PowerManager power=RuntimeEnvironment.getApplication().getSystemService(android.os.PowerManager.class);
        Shadows.shadowOf(power).setIsWakeLockLevelSupported(android.os.PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,false);
        ShadowPowerManager.reset();
        Line line=incoming();
        state(line,Call.STATE_ACTIVE);route(android.telecom.CallAudioState.ROUTE_EARPIECE);
        assertFalse(dark());
    }
    @Test public void proximityNeverDuringVoicemail(){
        android.os.PowerManager power=RuntimeEnvironment.getApplication().getSystemService(android.os.PowerManager.class);
        Shadows.shadowOf(power).setIsWakeLockLevelSupported(android.os.PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,true);
        Line line=incoming();
        Calls service=Calls.service;
        state(line,Call.STATE_ACTIVE);route(android.telecom.CallAudioState.ROUTE_EARPIECE);
        assertTrue(dark());
        app.iris.domain.Catalog.Greeting greeting=new app.iris.domain.Catalog.Greeting();
        greeting.audio="fixture";
        greeting.disclosed=true;
        ready(new Lender());
        Voicemail owner=(Voicemail)service.mail;
        CallPlan plan=new CallPlan(service,Calls.current);
        app.iris.domain.Session.Choice choice=new app.iris.domain.Session.Choice(greeting,"");
        DeviceChecks checks=new DeviceChecks(service,Calls.current);
        assertTrue(owner.authorize(checks,plan,choice));
        ActiveMail flow=new ActiveMail(owner,plan,choice,null,checks,null);
        ReflectionHelpers.setField(service.mail,"active",flow);
        service.mail.render();
        assertTrue(service.mail.owns(Calls.current));assertFalse(dark());
        service.outputs.changed();assertFalse(dark());
        // Takeover ends ownership without a Telecom callback.
        owner.complete(flow);
        assertTrue(dark());
        UsbTrial.live=null;
    }
    static PhoneAccountHandle sim(String id){
        return new PhoneAccountHandle(new ComponentName(RuntimeEnvironment.getApplication(),Calls.class),id);
    }
    /** An outgoing call that waits for a SIM, as Telecom presents it with "ask every time". */
    static Line choosing(PhoneAccountHandle... sims){
        Line line=incoming();
        ReflectionHelpers.setField(line.details,"mCallDirection",Call.Details.DIRECTION_OUTGOING);
        java.util.ArrayList<android.telecom.PhoneAccountSuggestion> offers=new java.util.ArrayList<>();
        for(PhoneAccountHandle sim:sims)
            offers.add(new android.telecom.PhoneAccountSuggestion(sim,android.telecom.PhoneAccountSuggestion.REASON_NONE,false));
        android.os.Bundle extras=new android.os.Bundle();
        extras.putParcelableArrayList(Call.EXTRA_SUGGESTED_PHONE_ACCOUNTS,offers);
        ReflectionHelpers.setField(line.details,"mIntentExtras",extras);
        state(line,Call.STATE_SELECT_PHONE_ACCOUNT);
        return line;
    }
    static View sheetView(AlertDialog dialog){return dialog.getWindow().getDecorView();}
    @Test public void simChoiceContinuesTheCall(){
        Line line=choosing(sim("one"),sim("two"));
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            AlertDialog picker=p.simDialog;assertTrue(picker.isShowing());
            assertFalse("only offered SIMs",Calls.service.selectAccount(Calls.current,sim("other")));
            assertNull(line.picked);
            View row=find(sheetView(picker),"Call with Line 2");
            assertTrue(row.getMinimumHeight()>=p.dp(48));
            click(sheetView(picker),"Call with Line 2");
            assertEquals(sim("two"),line.picked);
            assertFalse("system default untouched",line.defaulted);
            assertFalse(picker.isShowing());
            // Telecom can repeat the old state before it moves on. Do not ask twice.
            Calls.service.update(false);assertNull(p.simDialog);
            assertFalse(Calls.service.selectAccount(Calls.current,sim("one")));
            state(line,Call.STATE_DIALING);assertNull(p.simDialog);
            assertEquals(0,line.disconnected);
        }
    }
    @Test public void simChoiceCancelDisconnects(){
        Line line=choosing(sim("one"),sim("two"));
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            host.get().simDialog.cancel();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,line.disconnected);assertNull(line.picked);
        }
        line=choosing(sim("one"));
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            host.get().simDialog.getButton(-2).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,line.disconnected);assertNull(line.picked);
        }
    }
    @Test public void simChoiceSurvivesRotationAndCallEnd(){
        Line line=choosing(sim("one"),sim("two"));
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            AlertDialog before=host.get().simDialog;
            host.recreate();
            assertFalse(before.isShowing());
            AlertDialog after=host.get().simDialog;
            assertTrue(after.isShowing());assertNotSame(before,after);
            assertEquals("rotation keeps the call",0,line.disconnected);
            line.state=Call.STATE_DISCONNECTED;
            Calls.service.onCallRemoved(Calls.service.active.get(0));
            assertFalse(after.isShowing());assertTrue(host.get().isFinishing());
            assertEquals(0,line.disconnected);assertNull(line.picked);
        }
    }
    @Test public void simChoiceEmptyThenFilled(){
        Line line=choosing();
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            assertEquals("End call",p.simDialog.getButton(-2).getText().toString());
            // A late details update can still supply accounts, here through the older extra.
            android.os.Bundle late=new android.os.Bundle();
            late.putParcelableArrayList(Call.AVAILABLE_PHONE_ACCOUNTS,new java.util.ArrayList<>(java.util.Arrays.asList(sim("one"))));
            ReflectionHelpers.setField(line.details,"mIntentExtras",late);
            Calls.service.update(false);
            assertNotNull(find(sheetView(p.simDialog),"Call with Line 1"));
            assertEquals(0,line.disconnected);
            ReflectionHelpers.setField(line.details,"mIntentExtras",new android.os.Bundle());
            Calls.service.update(false);
            p.simDialog.getButton(-2).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,line.disconnected);
        }
    }
    @Test public void cannotClaimOrdinaryOrForeignCall(){
        Line line=incoming();
        assertFalse(Calls.service.answerForMail(Calls.current));
        assertEquals(0,line.answered);
        Calls.service.respond(Calls.current,false,null);
        Calls.service.respond(Calls.current,true,null);
        assertEquals(1,line.rejected);assertEquals(0,line.answered);
    }
    static View seekBar(View root){
        if(root instanceof android.widget.SeekBar)return root;
        if(root instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){View found=seekBar(group.getChildAt(i));if(found!=null)return found;}
        }
        return null;
    }
    static View find(View root,String label){
        if(label.contentEquals(root.getContentDescription()==null?"":root.getContentDescription()))return root;
        if(root instanceof TextView && label.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){View child=find(group.getChildAt(i),label);if(child!=null)return child;}
        }
        return null;
    }
    static void click(View root,String label){
        View target=find(root,label);assertNotNull(label,target);
        while(!target.isClickable() && target.getParent() instanceof View)target=(View)target.getParent();
        assertTrue(label,target.performClick());
    }
    @Test public void copyDeviceDiagnostics()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();
            m.mail.lock.open=true;
            TestPanel.show(m);
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue((dialog.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)!=0);
            click(dialog.getWindow().getDecorView(),"Copy Diagnostics");
            ClipData data=m.getSystemService(ClipboardManager.class).getPrimaryClip();
            assertNotNull(data);assertTrue(data.getDescription().getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE));
            String value=data.getItemAt(0).getText().toString();
            for(String field:new String[]{"Default dialer","MODIFY_PHONE_STATE","CAPTURE_AUDIO_OUTPUT","Voicemail is off"})
                assertTrue(field,value.contains(field));
            dialog.dismiss();
            UsbTrial test=new UsbTrial();test.ticket="123456";test.attach(m);
            test.session=new SessionPermit(0);
            test.session.end("private fixture 987654");
            value=TestPanel.diagnostics(new DeviceChecks(m),test);
            assertFalse(value.contains("123456"));assertFalse(value.contains("fixture"));assertFalse(value.contains("987654"));
            test.session=new SessionPermit(0);test.session.end("Android session connection was lost");
            assertTrue(TestPanel.diagnostics(new DeviceChecks(m),test).contains("connection was lost"));
        }
    }
    @Test public void stopSessionBeforeApproval()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            flush();
            Main m=host.get();m.mail.ready=true;m.mail.failed=false;
            UsbTrial test=new UsbTrial();test.ticket="123456";test.attach(m);
            test.session=new SessionPermit(UsbTrial.now());
            UsbTrial.live=test;
            VoicemailScreens.opened(m);
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(dialog.isShowing() && test.visible);
            assertNotNull(find(dialog.getWindow().getDecorView(),"Start voicemail"));
            assertEquals(2801,TrialStatus.status(m));
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertSame(SessionPermit.Stage.ENDED,test.session.stage);
            assertTrue(test.close);assertFalse(test.visible);
            assertEquals(2805,TrialStatus.status(m));
            assertNull(Calls.current);
        }finally{UsbTrial.live=null;}
    }
    /** Android access that behaves: one permission at a time, returned when dropped. */
    static final class Lender implements CallPermit.Platform {
        int held,opened,closed;
        public boolean available(boolean input){return true;}
        public boolean granted(boolean input){return held==(input?2:1);}
        public void open(boolean input){assertEquals(0,held);held=input?2:1;opened++;}
        public void close(){held=0;closed++;}
        public void ping(){}
    }
    private static Application phone(){
        Application app=RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_PHONE_STATE,
            android.Manifest.permission.READ_PHONE_NUMBERS,android.Manifest.permission.RECORD_AUDIO);
        Shadows.shadowOf(app.getSystemService(android.app.role.RoleManager.class)).addHeldRole("android.app.role.DIALER");
        Shadows.shadowOf(app.getSystemService(android.os.BatteryManager.class)).setIntProperty(
            android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY,80);
        return app;
    }
    private static UsbTrial ready(Lender lender){
        Application app=phone();
        UsbTrial test=new UsbTrial();
        test.ticket="123456";test.attach(app);
        test.session=new SessionPermit(UsbTrial.now());
        assertTrue(test.session.approve(UsbTrial.now()));
        assertTrue(test.session.check(lender,UsbTrial.now()));
        test.automation=automation(app,new SystemService(app));
        UsbTrial.live=test;
        return test;
    }
    /**
     * Stands in only for the system service on the far side of Binder. The UiAutomation and
     * Instrumentation classes in front of it are Android's own, so their state rules apply.
     */
    private static final class SystemService implements java.lang.reflect.InvocationHandler {
        final Application app;
        final java.util.List<String> adopted=new java.util.ArrayList<>();
        int dropped;
        boolean refuses;
        /** The "am instrument" process has died, so every call over Binder fails. */
        boolean dead;
        SystemService(Application app){this.app=app;}
        public Object invoke(Object proxy,java.lang.reflect.Method method,Object[] args)throws Throwable{
            if(dead)throw new android.os.DeadObjectException();
            if("adoptShellPermissionIdentity".equals(method.getName())){
                if(!refuses)for(String permission:(String[])args[1]){
                    adopted.add(permission);
                    Shadows.shadowOf(app).grantPermissions(permission);
                }
            }else if("dropShellPermissionIdentity".equals(method.getName())){
                dropped++;
                Shadows.shadowOf(app).denyPermissions(DeviceChecks.TX,DeviceChecks.RX);
            }
            Class<?> type=method.getReturnType();
            if(type==boolean.class)return true;
            return type==int.class?0:null;
        }
    }
    /**
     * Robolectric swaps UiAutomation's connected-state check for an empty method. This empty shadow takes
     * that one's place, so Android's own code runs.
     */
    @Implements(UiAutomation.class)
    public static class RealUiAutomation{}
    private static final int AUTOMATION_FLAGS=UiAutomation.FLAG_DONT_USE_ACCESSIBILITY |
        UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES;
    /** Android's UiAutomation, connected by Android's own connect(), in front of the stand-in service. */
    private static UiAutomation automation(Application app,SystemService service){
        try{
            Class<?> type=Class.forName("android.app.IUiAutomationConnection");
            Object connection=java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},service);
            UiAutomation automation=null;
            for(java.lang.reflect.Constructor<?> maker:UiAutomation.class.getDeclaredConstructors()){
                Class<?>[] wants=maker.getParameterTypes();
                if(wants.length!=2 || wants[1]!=type)continue;
                maker.setAccessible(true);
                Object first=wants[0]==Looper.class?Looper.getMainLooper():app;
                automation=(UiAutomation)maker.newInstance(first,connection);
            }
            ReflectionHelpers.callInstanceMethod(UiAutomation.class,automation,"connect",
                ReflectionHelpers.ClassParameter.from(int.class,AUTOMATION_FLAGS));
            return automation;
        }catch(Exception failure){throw new AssertionError(failure);}
    }
    /** A session checked by the real code, borrowing through the real UiAutomation. */
    private static UsbTrial verified(Application app,SystemService service)throws Exception{
        UsbTrial test=unverified(app,service);
        assertTrue(test.session.approve(UsbTrial.now()));
        UsbTrial.live=test;
        ReflectionHelpers.callInstanceMethod(test,"verify");
        return test;
    }
    @Test @Config(shadows=RealUiAutomation.class) public void realUiAutomationKeepsTheSessionReady()throws Exception{
        Application app=phone();
        try{
            SystemService service=new SystemService(app);
            UsbTrial test=verified(app,service);
            assertEquals(test.session.result,SessionPermit.Stage.READY,test.session.stage);
            assertTrue(test.ready());
            assertEquals(2803,TrialStatus.status(app));
            assertEquals(java.util.Arrays.asList(DeviceChecks.TX,DeviceChecks.RX),service.adopted);
            assertEquals(2,service.dropped);
            assertEquals(UsbTrial.AUTOMATION_FLAGS,AUTOMATION_FLAGS);
            // Why nothing may ask this object about itself: Android never marks it connected.
            UiAutomation real=test.automation;
            assertThrows(IllegalStateException.class,real::getServiceInfo);
        }finally{UsbTrial.live=null;}
    }
    /** iris-watch.sh looks for this line to tell a closed voicemail from one that cannot start. */
    @Test @Config(shadows=RealUiAutomation.class) public void theWatcherHearsThatVoicemailIsOn()throws Exception{
        Application app=phone();
        try{
            UsbTrial test=unverified(app,new SystemService(app));
            StringBuilder printed=new StringBuilder();
            Class<?> type=Class.forName("android.app.IInstrumentationWatcher");
            ReflectionHelpers.setField(Instrumentation.class,test,"mWatcher",
                java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(proxy,method,args)->{
                    if("instrumentationStatus".equals(method.getName()))
                        printed.append(((android.os.Bundle)args[2]).getString(Instrumentation.REPORT_KEY_STREAMRESULT));
                    return null;
                }));
            assertTrue(test.session.approve(UsbTrial.now()));
            UsbTrial.live=test;
            assertEquals("",printed.toString());
            ReflectionHelpers.callInstanceMethod(test,"verify");
            assertEquals(SessionPermit.Stage.READY,test.session.stage);
            assertEquals("ready=yes\n",printed.toString());
        }finally{UsbTrial.live=null;}
    }
    private static UsbTrial unverified(Application app,SystemService service){
        Shadows.shadowOf(app).grantPermissions(-1,android.os.Process.SHELL_UID,DeviceChecks.TX,DeviceChecks.RX);
        UsbTrial test=new UsbTrial();
        test.ticket="123456";test.token=TOKEN;test.attach(app);
        // Robolectric's Instrumentation hands out whatever this field holds. Android's own finish() reads the other.
        UiAutomation automation=automation(app,service);
        ReflectionHelpers.setField((Object)Shadow.extract(test),"uiAutomation",automation);
        ReflectionHelpers.setField(Instrumentation.class,test,"mUiAutomation",automation);
        test.session=new SessionPermit(UsbTrial.now());
        return test;
    }
    private static final String TOKEN="0123456789abcdef0123456789abcdef";
    private static void boot(Application app,int count){
        android.provider.Settings.Global.putInt(app.getContentResolver(),android.provider.Settings.Global.BOOT_COUNT,count);
    }
    private static String log(Application app){return SessionLog.read(app);}
    private static CharSequence notice(){
        Notification n=posted(129);
        return n==null?"":n.extras.getCharSequence(Notification.EXTRA_TITLE);
    }
    /** The crash of 23 December: the process behind "am instrument" had died before the session finished. */
    @Test @Config(shadows=RealUiAutomation.class) public void deadLenderLeavesTheDialerRunning()throws Exception{
        Application app=phone();boot(app,4);
        try{
            SystemService service=new SystemService(app);
            UsbTrial test=verified(app,service);
            KeepOn.approve(app,TOKEN);
            assertTrue(test.ready());
            service.dead=true;TrialStatus.asked=true;
            long before=UsbTrial.now();
            // Runs the real loop and the real Instrumentation.finish() on Robolectric's clock.
            test.onStart();
            assertEquals(SessionPermit.LENDER_GONE,test.session.result);
            assertTrue("noticed after "+(UsbTrial.now()-before)+" ms",UsbTrial.now()-before<15000);
            assertNull(UsbTrial.live);
            assertFalse(Voicemail.ready());
            assertEquals("no notification claims that voicemail is on","",notice().toString());
            assertEquals(TrialStatus.RESTARTING,TrialStatus.status(app));
            assertTrue(log(app),log(app).contains("Voicemail stopped · The program that keeps voicemail on was closed"));
            // Calls still ring and can be answered.
            Line line=incoming();
            assertEquals("",Calls.service.mail.label(Calls.current));
            Calls.service.respond(Calls.current,true,null);
            assertEquals(1,line.answered);
        }finally{UsbTrial.live=null;}
    }
    /** Android refused the connection, finish() fails too, and "am instrument" would wait for ever. */
    @Test @Config(shadows=RealUiAutomation.class) public void aStartThatCannotFinishLetsTheWatcherTryAgain()throws Exception{
        Application app=phone();boot(app,4);
        for(boolean noticed:new boolean[]{true,false})try{
            SystemService service=new SystemService(app);
            UsbTrial test=verified(app,service);
            KeepOn.approve(app,TOKEN);
            service.dead=true;TrialStatus.asked=noticed;
            test.onStart();
            assertEquals("a watcher that waits is let go, one that knows is not",!noticed,ShadowProcess.wasKilled(android.os.Process.myPid()));
            assertEquals(!noticed,log(app).contains("so that voicemail can start again"));
        }finally{UsbTrial.live=null;TrialStatus.asked=false;}
    }
    /** A permission nobody can give back must not stay with the dialer. */
    @Test @Config(shadows=RealUiAutomation.class) public void lenderThatDiesWhileLendingIsNotKept()throws Exception{
        Application app=phone();boot(app,4);
        try{
            SystemService service=new SystemService(app);
            UsbTrial test=verified(app,service);
            Shadows.shadowOf(app).grantPermissions(DeviceChecks.RX);
            service.dead=true;
            test.onStart();
            assertTrue(ShadowProcess.wasKilled(android.os.Process.myPid()));
            assertTrue(log(app).contains("closed itself to give back a permission"));
        }finally{UsbTrial.live=null;}
    }
    private static UsbTrial create(Application app,SystemService service,String token,boolean restart)throws Exception{
        UsbTrial test=unverified(app,service);
        ReflectionHelpers.setField(Instrumentation.class,test,"mAppContext",app);
        android.os.Bundle args=new android.os.Bundle();
        args.putString("approval","SESSION");args.putString("ticket","123456");
        if(token!=null)args.putString("token",token);
        if(restart)args.putString("restart","yes");
        test.begin(args);
        return test;
    }
    @Test @Config(shadows=RealUiAutomation.class) public void restartNeedsTheRightTokenAndOpensNothing()throws Exception{
        Application app=phone();boot(app,4);
        try{
            // The first start always asks, even with a token.
            UsbTrial first=create(app,new SystemService(app),TOKEN,false);
            assertSame(SessionPermit.Stage.APPROVAL,first.session.stage);
            Shadows.shadowOf(app.getSystemService(android.os.PowerManager.class)).turnScreenOn(true);
            first.visible=true;first.approve();
            assertEquals(first.session.result,SessionPermit.Stage.CHECKING,first.session.stage);
            assertTrue(KeepOn.wanted(app));
            assertFalse(app.getSharedPreferences("iris-voicemail-session",0).getAll().toString().contains(TOKEN));
            UsbTrial.live=null;
            // A new start from the PC replaces the earlier approval, so nothing waits for a watcher that has gone.
            create(app,new SystemService(app),"f123456789abcdef0123456789abcdef",false);
            assertFalse(KeepOn.wanted(app));UsbTrial.live=null;
            KeepOn.approve(app,TOKEN);
            // Wrong, missing and malformed tokens fall back to the owner's approval.
            for(String wrong:new String[]{"f123456789abcdef0123456789abcdef",null,"","x"}){
                UsbTrial refused=create(app,new SystemService(app),wrong,true);
                assertSame(SessionPermit.Stage.APPROVAL,refused.session.stage);assertFalse(refused.resumed);
                UsbTrial.live=null;
            }
            // The right one goes straight to the access check, and nothing opens on the screen.
            SystemService service=new SystemService(app);
            UsbTrial again=create(app,service,TOKEN,true);
            assertTrue(again.resumed);assertSame(SessionPermit.Stage.CHECKING,again.session.stage);
            while(Shadows.shadowOf(app).getNextStartedActivity()!=null){}
            android.os.SystemClock.sleep(1000);
            Thread.sleep(1);
            Shadows.shadowOf(app).denyPermissions(DeviceChecks.TX,DeviceChecks.RX);
            // Stops the loop once it is ready.
            Thread stopper=new Thread(()->{
                while(again.session.stage!=SessionPermit.Stage.READY && again.session.stage!=SessionPermit.Stage.ENDED)Thread.yield();
                again.session.end("Stopped by owner");
            });
            stopper.start();again.onStart();stopper.join();
            assertEquals("Stopped by owner",again.session.result);
            assertNull(Shadows.shadowOf(app).getNextStartedActivity());
            assertTrue(log(app),log(app).contains("Voicemail ready again after a restart"));
            assertFalse(log(app).contains(TOKEN));assertFalse(log(app).contains("123456"));
            UsbTrial.live=null;
            // A reboot and Stop each end it.
            boot(app,5);
            assertFalse(create(app,new SystemService(app),TOKEN,true).resumed);UsbTrial.live=null;
            boot(app,4);
            UsbTrial last=create(app,new SystemService(app),TOKEN,true);assertTrue(last.resumed);
            last.stop("Stopped by owner");UsbTrial.live=null;
            assertFalse(KeepOn.wanted(app));
            assertFalse(create(app,new SystemService(app),TOKEN,true).resumed);
        }finally{UsbTrial.live=null;}
    }
    @Test public void watcherIsToldWhenToRestart()throws Exception{
        Application app=phone();boot(app,4);
        String other="f123456789abcdef0123456789abcdef";
        try{
            assertEquals(TrialStatus.FORGET,TrialStatus.watch(app,TOKEN));
            KeepOn.approve(app,TOKEN);
            assertEquals(TrialStatus.FORGET,TrialStatus.watch(app,other));
            assertEquals(TrialStatus.FORGET,TrialStatus.watch(app,null));
            assertEquals(TrialStatus.GO,TrialStatus.watch(app,TOKEN));
            assertEquals("",notice().toString());
            assertNull("it usually comes back within seconds",posted(130));
            Screens.front=true;
            assertEquals(TrialStatus.IN_USE,TrialStatus.watch(app,TOKEN));
            Screens.front=false;
            // Choosing a file for a backup or an import happens in another app, on top of Iris.
            android.app.ActivityManager tasks=app.getSystemService(android.app.ActivityManager.class);
            android.app.ActivityManager.AppTask task=org.robolectric.shadows.ShadowAppTask.newInstance();
            android.app.ActivityManager.RecentTaskInfo top=new android.app.ActivityManager.RecentTaskInfo();
            ((org.robolectric.shadows.ShadowAppTask)Shadow.extract(task)).setTaskInfo(top);
            Shadows.shadowOf(tasks).setAppTasks(java.util.Collections.singletonList(task));
            top.topActivity=new ComponentName("com.example.files","Picker");
            assertEquals("a file picker is open",TrialStatus.IN_USE,TrialStatus.watch(app,TOKEN));
            top.topActivity=new ComponentName(app,"app.iris.Main");
            assertEquals(TrialStatus.GO,TrialStatus.watch(app,TOKEN));
            // A greeting being recorded, or a backup being written, is never cut short by a restart.
            java.util.concurrent.CountDownLatch written=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Future<?> backup=MailStore.IO.submit(()->{written.await();return null;});
            assertEquals("a backup is being written",TrialStatus.WAIT,TrialStatus.watch(app,TOKEN));
            written.countDown();backup.get();
            for(int i=0;i<200 && MailStore.writing();i++)Thread.sleep(5);
            GreetingRecorder.capturing=true;
            assertEquals(TrialStatus.WAIT,TrialStatus.watch(app,TOKEN));
            GreetingRecorder.capturing=false;
            assertEquals(TrialStatus.GO,TrialStatus.watch(app,TOKEN));
            // A session whose "am instrument" is gone stops claiming to be ready at once.
            UsbTrial test=ready(new Lender());test.token=TOKEN;
            assertTrue(Voicemail.ready());
            assertEquals(TrialStatus.WAIT,TrialStatus.watch(app,TOKEN));
            assertFalse(Voicemail.ready());
            UsbTrial.live=null;
            // Never in the middle of a call, ringing or answered.
            Line line=incoming();
            assertEquals(TrialStatus.WAIT,TrialStatus.watch(app,TOKEN));
            line.state=Call.STATE_ACTIVE;
            assertEquals(TrialStatus.WAIT,TrialStatus.watch(app,TOKEN));
            Calls.current=null;Calls.service=null;
            app.getSystemService(android.media.AudioManager.class).setMode(android.media.AudioManager.MODE_IN_CALL);
            assertEquals(TrialStatus.WAIT,TrialStatus.watch(app,TOKEN));
            app.getSystemService(android.media.AudioManager.class).setMode(android.media.AudioManager.MODE_NORMAL);
            assertEquals(TrialStatus.GO,TrialStatus.watch(app,TOKEN));
            // It keeps trying for as long as the owner wants voicemail.
            advance(3600000);
            assertEquals(TrialStatus.GO,TrialStatus.watch(app,TOKEN));
            KeepOn.stop(app);
            assertEquals(TrialStatus.FORGET,TrialStatus.watch(app,TOKEN));
            assertEquals(TrialStatus.OFF,TrialStatus.status(app));
        }finally{UsbTrial.live=null;Screens.front=false;}
    }
    @Test public void offForMoreThanAMinuteIsSaidOnce()throws Exception{
        Application app=phone();boot(app,4);
        try{
            KeepOn.approve(app,TOKEN);
            SessionNotice.down(app,"Iris was killed by the phone (o-kill)");
            advance(50000);assertNull(posted(130));
            // The watcher asks again and again. That must not start the minute afresh.
            TrialStatus.watch(app,TOKEN);
            advance(11000);
            Notification off=posted(130);
            assertNotNull("said after a minute",off);
            assertEquals("Voicemail is off",off.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
            assertTrue(off.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
                off.extras.getCharSequence(Notification.EXTRA_TEXT).toString().startsWith("Iris was killed by the phone (o-kill)."));
            assertEquals(java.util.Collections.singletonList("Turn on"),actions(off));
            // Working again takes it away and leaves an alarm behind for the case that everything dies.
            UsbTrial test=ready(new Lender());
            SessionNotice.on(app);
            assertNull(posted(130));
            assertEquals("app.iris.SessionService",Shadows.shadowOf(app).getNextStartedService().getComponent().getClassName());
            assertFalse(Shadows.shadowOf(app.getSystemService(android.app.AlarmManager.class)).getScheduledAlarms().isEmpty());
            // Stop is the owner's wish. It is never reported as a fault.
            KeepOn.stop(app);UsbTrial.live=null;
            SessionNotice.down(app,"");advance(200000);
            assertNull(posted(130));
            assertTrue(Shadows.shadowOf(app.getSystemService(android.app.AlarmManager.class)).getScheduledAlarms().isEmpty());
        }finally{UsbTrial.live=null;}
    }
    @Test public void aLostPermissionIsNamedAndWaitedFor()throws Exception{
        Application app=phone();boot(app,4);
        try{
            KeepOn.approve(app,TOKEN);
            assertEquals(TrialStatus.GO,TrialStatus.watch(app,TOKEN));
            Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.READ_PHONE_STATE);
            assertEquals("no session that must fail",TrialStatus.BLOCKED,TrialStatus.watch(app,TOKEN));
            advance(61000);
            Notification off=posted(130);
            assertEquals("Iris lost the Phone permission. Fix that and voicemail starts by itself.",
                off.extras.getCharSequence(Notification.EXTRA_TEXT).toString());
            assertEquals(java.util.Collections.singletonList("Fix"),actions(off));
            Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_PHONE_STATE);
            assertEquals(TrialStatus.GO,TrialStatus.watch(app,TOKEN));
            Shadows.shadowOf(app.getSystemService(android.app.role.RoleManager.class)).removeHeldRole("android.app.role.DIALER");
            assertEquals(TrialStatus.BLOCKED,TrialStatus.watch(app,TOKEN));
            assertEquals("Iris is not your phone app any more.",DeviceChecks.blocked(app));
        }finally{UsbTrial.live=null;}
    }
    @Test public void aMessageThatCouldNotBeSavedIsTriedAgain()throws Exception{
        Application app=phone();
        // A file where the library folder belongs stands for a phone that cannot write.
        java.io.File mail=new java.io.File(app.getNoBackupFilesDir(),"mail");
        assertTrue(mail.createNewFile());
        UsbTrial.unsaved=true;
        for(int k=0;k<2;k++){
            UsbTrial.recover(app);
            MailStore.IO.submit(()->{}).get();
            assertTrue("asked for again",UsbTrial.unsaved);
        }
    }
    @Test public void everyReasonIsASentence(){
        assertEquals("Iris was closed because a permission changed",SessionLog.sentence(SessionLog.reason(8,"")));
        assertEquals("Iris crashed",SessionLog.sentence(SessionLog.reason(4,"")));
        assertEquals("Iris closed itself",SessionLog.sentence(SessionLog.reason(1,"")));
        assertEquals("The phone ran low on memory",SessionLog.sentence(SessionLog.reason(3,"")));
        assertEquals("Android closed Iris (reason 16)",SessionLog.sentence(SessionLog.reason(16,"")));
        assertEquals("Iris was killed by the phone (o-kill)",SessionLog.sentence(SessionLog.reason(13,"o-kill(2)")));
    }
    @Test public void everythingDeadIsNoticedByTheAlarm()throws Exception{
        Application app=phone();boot(app,4);
        KeepOn.approve(app,TOKEN);
        // A fresh process after a kill. Nothing had the time to write down when voicemail went off.
        new OffWatch().onReceive(app,new android.content.Intent());
        advance(61000);
        assertNotNull(posted(130));
    }
    @Test public void readyNotificationNeedsALiveSession(){
        Application app=phone();
        SessionService service=Robolectric.buildService(SessionService.class).create().get();
        // Android restarts the service by itself after a kill. There is no session then.
        service.onStartCommand(null,0,1);
        assertEquals("",notice().toString());
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
        service.onStartCommand(new android.content.Intent(),0,2);
        assertTrue("a late start does not claim a session either",!SessionService.shown);
        try{
            ready(new Lender());
            service.onStartCommand(new android.content.Intent(),0,3);
            assertTrue(SessionService.shown);
        }finally{UsbTrial.live=null;SessionService.shown=false;}
    }
    /** Voicemail that fails at every question. The phone must not care. */
    private static final class Broken extends MailControl {
        Broken(Calls calls){super(calls);}
        String label(Call call){throw new IllegalStateException();}
        void request(CallScreen screen,Call call){throw new IllegalStateException();}
        void added(Call call){throw new IllegalStateException();}
        void changed(){throw new IllegalStateException();}
        void removed(Call call){throw new IllegalStateException();}
        void normal(Call call){throw new NoClassDefFoundError();}
        boolean ownerChose(Call call,boolean answering){throw new IllegalStateException();}
        void cancel(){throw new IllegalStateException();}
        boolean owns(Call call){throw new NoClassDefFoundError();}
    }
    private static final class Handled extends MailControl {
        final Progress stage;final int[] cancelled;
        Handled(Calls calls,Progress stage,int[] cancelled){super(calls);this.stage=stage;this.cancelled=cancelled;}
        String label(Call call){return "";}
        void request(CallScreen screen,Call call){}
        boolean owns(Call call){return true;}
        Progress progress(){return stage;}
        void cancel(){cancelled[0]++;}
    }
    @Test public void brokenVoicemailNeverStopsACall()throws Exception{
        for(boolean yes:new boolean[]{true,false}){
            Line line=incoming();Calls service=Calls.service;Call call=Calls.current;
            ReflectionHelpers.setField(service,"mail",new Broken(service));
            service.update(true);
            assertNotNull("the call is announced",posted(11));
            try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                // The normal screen cannot be drawn, so the plain one has the buttons.
                click(host.get().getWindow().getDecorView(),yes?"Answer":"Decline");
            }
            assertEquals(yes?1:0,line.answered);
            line.state=Call.STATE_DISCONNECTED;service.onCallRemoved(call);
            assertNull(Calls.current);assertNull(Calls.service);
            resetCalls();
        }
    }
    @Test public void leftOpenInTheBackgroundIrisLetsGoOfItsPage()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            m.dial="123";m.tab=2;m.render();
            host.pause().stop();advance(30000);
            int full=m.root.getChildCount();
            m.onStart();host.resume();host.pause();m.onStop();advance(61000);
            assertEquals("freed after a minute away",full-1,m.root.getChildCount());
            // Late work, such as a finished import, waits for the owner too.
            m.render();assertEquals(full-1,m.root.getChildCount());
            m.onStart();flush();
            assertEquals(full,m.root.getChildCount());assertEquals("123",m.dial);
        }
    }
    @Test public void aClosedScreenGivesItsMemoryBack()throws Exception{
        ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup();flush();
        int before=Tidy.runs;
        host.pause().stop().destroy();advance(Tidy.AFTER+1000);
        assertEquals("swiped out of the recents",before+1,Tidy.runs);
        Line line=incoming();
        ActivityController<Phone> screen=Robolectric.buildActivity(Phone.class).setup();screen.pause().stop().destroy();
        advance(Tidy.AFTER+1000);
        assertEquals("not during a call",before+1,Tidy.runs);
        line.state=Call.STATE_DISCONNECTED;Calls.service.onCallRemoved(Calls.current);
        advance(Tidy.DURING_CALL+1000);
        assertEquals("but after it",before+2,Tidy.runs);
    }
    @Test public void damagedCallerDataNeverStopsACall(){
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("iris",0);
        String key=PhoneBook.key("00000");
        // Wrong types, as a failed import or an old version could leave behind.
        p.edit().putString("lastRing:"+key,"x").putString("spam:"+key,"x").putInt("trusted:"+key,1).putString("quiet","x").commit();
        Line line=incoming();
        assertNotNull(Calls.current);assertNotNull(posted(11));
        Calls.service.respond(Calls.current,true,null);
        assertEquals(1,line.answered);
        line.state=Call.STATE_DISCONNECTED;Calls.service.onCallRemoved(Calls.current);
        assertNull(Calls.current);
    }
    @Test public void callLeftBehindByAKillKeepsItsControls()throws Exception{
        Application app=phone();
        org.robolectric.shadows.ShadowTelecomManager telecom=Shadows.shadowOf(app.getSystemService(TelecomManager.class));
        android.media.AudioManager audio=app.getSystemService(android.media.AudioManager.class);
        assertFalse(CallRescue.check(app));
        telecom.setIsInCall(true);audio.setMode(android.media.AudioManager.MODE_IN_CALL);
        // An ordinary call. The microphone is the owner's business.
        assertTrue(CallRescue.check(app));
        assertFalse(audio.isMicrophoneMute());
        assertEquals("Call in progress",posted(CallRescue.NOTICE).extras.getCharSequence(Notification.EXTRA_TITLE).toString());
        boot(app,4);KeepOn.approve(app,TOKEN);
        assertEquals("the watcher may open the screen",TrialStatus.RESCUE,TrialStatus.watch(app,TOKEN));
        KeepOn.stop(app);
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            assertFalse("the screen stays",p.isFinishing());
            assertNull("nothing covers it",posted(CallRescue.NOTICE));
            View all=p.getWindow().getDecorView();
            click(all,"Mute");assertTrue(audio.isMicrophoneMute());advance(300);
            click(p.getWindow().getDecorView(),"Unmute");assertFalse(audio.isMicrophoneMute());advance(300);
            click(p.getWindow().getDecorView(),"Speaker");click(p.getWindow().getDecorView(),"End call");
            telecom.setIsInCall(false);advance(2000);
            assertTrue("and leaves with the call",p.isFinishing());
        }
        // Voicemail had answered. The caller must not hear the room.
        telecom.setIsInCall(true);CallRescue.answering(app);
        assertTrue(CallRescue.check(app));
        assertTrue(audio.isMicrophoneMute());
        assertEquals(java.util.Arrays.asList("End call","Take call"),actions(posted(CallRescue.NOTICE)));
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            click(p.getWindow().getDecorView(),"Take call");
            assertFalse(audio.isMicrophoneMute());assertNull(posted(CallRescue.NOTICE));assertFalse(CallRescue.voicemail(app));
        }
        // A marker from a call that is over changes nothing in the next one.
        CallRescue.answering(app);telecom.setIsInCall(false);
        assertFalse(CallRescue.check(app));assertFalse(CallRescue.voicemail(app));
    }
    @Test public void hangingUpAndDecliningKeepTheSession()throws Exception{
        try{
            UsbTrial test=ready(new Lender());
            for(int i=0;i<12;i++){
                Line line=incoming();Calls service=Calls.service;Call call=Calls.current;headset(service);
                if(i%3==0)service.respond(call,false,null);
                else try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                    Voicemail owner=send(host.get());
                    if(i%3==1)service.respond(call,false,null);
                    else owner.cancel();
                }
                line.state=Call.STATE_DISCONNECTED;
                service.onCallRemoved(call);flush();
                assertSame("round "+i,SessionPermit.Stage.READY,test.session.stage);
                assertTrue(test.ready() && Voicemail.finished());
                resetCalls();
            }
        }finally{UsbTrial.live=null;}
    }
    @Test public void logOfStopsIsSmallFixedAndInDiagnostics()throws Exception{
        Application app=phone();
        assertEquals("killed by the phone (o-kill)",SessionLog.reason(ApplicationExitInfo.REASON_OTHER,"o-kill(2)"));
        assertEquals("swiped away",SessionLog.reason(ApplicationExitInfo.REASON_USER_REQUESTED,"remove task"));
        assertEquals("",SessionLog.reason(ApplicationExitInfo.REASON_USER_REQUESTED,"stop app.iris.device due to start instr"));
        assertFalse(SessionLog.reason(ApplicationExitInfo.REASON_OTHER,"private 987654").contains("987654"));
        for(int i=0;i<60;i++)SessionLog.add(app,"Voicemail stopped · round "+i);
        String[] rows=log(app).split("\n");
        assertEquals(SessionLog.ROWS,rows.length);
        assertTrue(rows[rows.length-1].endsWith("round 59"));
        assertTrue(Capabilities.inspect(app).report().contains("Voicemail stops and restarts\n"));
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();m.mail.lock.open=true;boot(app,4);KeepOn.approve(app,TOKEN);
            assertTrue(VoicemailScreens.state(m).contains("trying to restart"));
            TestPanel.show(m);
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            click(dialog.getWindow().getDecorView(),"Copy Diagnostics");
            String copied=m.getSystemService(ClipboardManager.class).getPrimaryClip().getItemAt(0).getText().toString();
            assertTrue(copied.contains("round 59"));
            // Stop also works while voicemail is waiting to restart.
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse(KeepOn.wanted(app));
        }
    }
    @Test @Config(shadows=RealUiAutomation.class) public void refusedProbeKeepsRingingAndEndsTheSession()throws Exception{
        Application app=phone();
        try{
            SystemService service=new SystemService(app);
            UsbTrial test=verified(app,service);
            assertTrue(test.ready());
            // The service stops lending, as when the PC's watcher process has gone.
            service.refuses=true;
            Line line=incoming();Calls calls=Calls.service;headset(calls);
            try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                choose(host.get(),CallWheel.RIGHT);
                Voicemail owner=(Voicemail)calls.mail;
                CallPlan plan=ReflectionHelpers.getField(owner,"pending");
                assertNotNull(plan);
                assertFalse(owner.authorize(new DeviceChecks(calls,Calls.current),plan,greeting()));
            }
            assertEquals(0,line.answered);
            assertEquals(0,line.disconnected);
            assertSame(SessionPermit.Stage.ENDED,test.session.stage);
            assertFalse(test.ready());
            assertEquals(2805,TrialStatus.status(app));
        }finally{UsbTrial.live=null;}
    }
    private static void headset(Calls service){
        android.telecom.CallEndpoint endpoint=new android.telecom.CallEndpoint("Headset",
            android.telecom.CallEndpoint.TYPE_BLUETOOTH,new android.os.ParcelUuid(java.util.UUID.randomUUID()));
        CallOutputs.Option item=CallOutputs.Modern.option(endpoint);
        service.outputs.active=item;service.outputs.options.add(item);service.outputs.modern=true;
    }
    private static Session.Choice greeting(){
        app.iris.domain.Catalog.Greeting g=new app.iris.domain.Catalog.Greeting();
        g.audio="fixture";g.disclosed=true;
        return new Session.Choice(g,"");
    }
    /** Taps Send and delivers a controlled worker result without opening real audio. */
    private static Voicemail send(Phone p){
        Calls service=Calls.service;
        Call call=Calls.current;
        choose(p,CallWheel.RIGHT);
        Voicemail owner=(Voicemail)service.mail;
        CallPlan plan=ReflectionHelpers.getField(owner,"pending");
        assertNotNull(plan);
        DeviceChecks checks=new DeviceChecks(service,call);
        Session.Choice choice=greeting();
        assertTrue(owner.authorize(checks,plan,choice));
        owner.validated(p,plan,choice,null,checks);
        // A repeated worker result answers nothing twice.
        owner.validated(p,plan,choice,null,checks);
        return owner;
    }
    @Test public void phoneReportRejectsLostSessionAndUnconfirmedCleanup()throws Exception{
        Application app=phone();
        try{
            UsbTrial test=ready(new Lender());
            assertTrue(Capabilities.inspect(app).session);
            test.automation=null;
            Capabilities lost=Capabilities.inspect(app);
            assertFalse(lost.session);
            assertEquals(2807,TrialStatus.status(app));
            assertFalse(lost.report().contains(test.ticket));
            UsbTrial.live=null;
            String utc="2026-12-22 10:00:00.000 UTC";
            TrialReport.store(app).edit().putString("history","private-fixture")
                .putString("failure",utc+" · BOUND/VALIDATING · private-fixture 123456")
                .putBoolean("ended",false).commit();
            Capabilities stopped=Capabilities.inspect(app);
            assertTrue(stopped.cleanup.contains("Unverified"));
            assertFalse(stopped.report().contains("private-fixture"));
            assertFalse(stopped.report().contains("123456"));
            TrialReport.store(app).edit().putString("history","private-fixture\nCleanup · Release could not be verified")
                .putString("failure",utc+" · BOUND/VALIDATING · Android revoked test access")
                .putBoolean("ended",true).commit();
            Capabilities failed=Capabilities.inspect(app);
            assertTrue(failed.trialFailure.contains("BOUND/VALIDATING · Android revoked test access"));
            assertEquals("Release could not be verified",failed.cleanup);
            assertFalse(failed.session);assertFalse(failed.report().contains("private-fixture"));
        }finally{UsbTrial.live=null;TrialReport.store(app).edit().clear().commit();}
    }
    private static final String ON="On. Iris answers when you don't.";
    private static android.widget.Switch toggle(View root){return (android.widget.Switch)find(root,"Answer for me",android.widget.Switch.class);}
    private static View find(View root,String label,Class<? extends View> kind){
        if(kind.isInstance(root) && label.contentEquals(String.valueOf(root.getContentDescription())))return root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View found=find(((ViewGroup)root).getChildAt(i),label,kind);if(found!=null)return found;
        }
        return null;
    }
    /** Record, name, tick and turn on, all from one dialog. */
    @Test public void oneScreenMakesAGreeting()throws Exception{
        phone();
        for(boolean says:new boolean[]{true,false})try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();flush();
            LocalMail mail=m.mail;
            mail.vault=new app.iris.data.Vault(new java.io.File(m.getCacheDir(),"compose"+says),
                javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            mail.ready=true;mail.failed=false;mail.lock.open=true;mail.publish(mail.vault.load(),true);
            mail.greetings.compose();
            Recorder r=m.recorder;
            assertFalse("nothing to use yet",r.save.isEnabled());assertFalse("the owner ticks it, not Iris",r.says.isChecked());
            java.nio.ByteBuffer sound=java.nio.ByteBuffer.allocate(32000).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            for(int i=0;i<16000;i++)sound.putShort((short)(6000*Math.sin(i/9d)));
            try(app.iris.data.PcmFile.Writer w=mail.vault.create(16000)){
                w.bytes(sound.array(),0,32000);r.finished(w.finish(w.frames()),"Review",new float[48]);
            }
            r.name.setText("At work");r.says.setChecked(says);
            assertTrue(r.save.isEnabled());r.save.performClick();flush();
            app.iris.domain.Catalog.Greeting made=mail.data.greetings.get(mail.data.fallback);
            assertEquals("At work",made.name);assertTrue(made.enabled);
            assertEquals("a caller is recorded only if the greeting says so",says,made.accepts());
        }
    }
    /** The line at the top of the Voicemail page while it stays open. */
    @Test public void voicemailPageFollowsTheSession()throws Exception{
        phone();
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();View page=m.getWindow().getDecorView();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
            m.mail.lock.open=true;m.mail.ready=true;m.mail.failed=false;m.prefs.edit().putBoolean("autoAnswer",true).commit();
            m.mail.data.voicemailEnabled=true;
            app.iris.domain.Catalog.Greeting g=new app.iris.domain.Catalog.Greeting();g.name="Usual";g.audio="fixture";g.disclosed=true;
            m.mail.data.greetings.put(g.id,g);m.mail.data.fallback=g.id;m.tab=0;m.render();
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(VoicemailScreens.permissions(m));m.render();
            assertNull(find(page,ON));assertNotNull(find(page,"Turn on voicemail"));
            assertFalse("the switch never claims more than is true",toggle(page).isChecked());
            ready(new Lender());
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
            assertNotNull("ready is shown without reopening the page",find(page,ON));assertTrue(toggle(page).isChecked());
            UsbTrial.live.session.end(SessionPermit.LENDER_GONE);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
            assertNull("a dead session is never called ready",find(page,ON));assertFalse(toggle(page).isChecked());
        }finally{UsbTrial.live=null;}
    }
    /** The caller hangs up, and Android closes the call's audio before Telecom says so. */
    @Test public void aFinishedMessageWaitsForWhoHungUp()throws Exception{
        phone();
        try{
            android.media.AudioManager audio=RuntimeEnvironment.getApplication().getSystemService(android.media.AudioManager.class);
            for(boolean confirmed:new boolean[]{true,false}){
                ready(new Lender());
                Line line=incoming();Calls service=Calls.service;headset(service);
                app.iris.domain.Catalog.Greeting greeting=new app.iris.domain.Catalog.Greeting();
                greeting.audio="fixture";greeting.disclosed=true;
                Voicemail owner=(Voicemail)service.mail;
                CallPlan plan=new CallPlan(service,Calls.current);
                app.iris.domain.Session.Choice choice=new app.iris.domain.Session.Choice(greeting,"");
                DeviceChecks checks=new DeviceChecks(service,Calls.current);
                assertTrue(owner.authorize(checks,plan,choice));
                ActiveMail flow=new ActiveMail(owner,plan,choice,null,checks,Calls.screen==null?new Quiet():Calls.screen);
                ReflectionHelpers.setField(owner,"active",flow);
                line.state=Call.STATE_ACTIVE;
                ReflectionHelpers.setField(flow.session,"state",app.iris.domain.Session.State.RECORDING_REPLY);
                for(String on:new String[]{"started","working","muteRequested","muted"})ReflectionHelpers.setField(flow,on,true);
                ReflectionHelpers.setField(flow,"path","7-1");
                audio.setMode(android.media.AudioManager.MODE_NORMAL);
                flow.check();
                assertFalse("not given up yet",(Boolean)ReflectionHelpers.getField(flow,"cancelled"));
                assertEquals(0,line.disconnected);
                if(confirmed){
                    ReflectionHelpers.setField(line.details,"mDisconnectCause",new android.telecom.DisconnectCause(android.telecom.DisconnectCause.REMOTE));
                    line.state=Call.STATE_DISCONNECTED;flow.check();
                    assertTrue("the message is kept",flow.remote);
                }else{
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
                    assertTrue("without an answer it is refused",(Boolean)ReflectionHelpers.getField(flow,"cancelled"));
                }
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                UsbTrial.live=null;Calls.current=null;Calls.service=null;
            }
        }finally{UsbTrial.live=null;Calls.current=null;Calls.service=null;}
    }
    private static final class Quiet implements CallScreen {
        public void toast(String message){}
        public void finish(){}
        public boolean isFinishing(){return false;}
        public void refresh(){}
        public void audioChanged(){}
        public void renameCaller(String key,String name){}
        public boolean ready(){return true;}
        public boolean visible(){return true;}
        public void keepOn(boolean on){}
        public void explain(String title,String message){}
        public android.os.CancellationSignal unlock(Runnable done,Runnable failed){return new android.os.CancellationSignal();}
    }
    @Test public void lostSessionOffersNothingAndCallsRing()throws Exception{
        try{
            Application app=phone();
            UsbTrial old=ready(new Lender());
            Line line=incoming();headset(Calls.service);
            DeviceChecks previous=new DeviceChecks(Calls.service,Calls.current);
            assertEquals("",previous.missing(true));
            assertEquals("Send to voicemail",Calls.service.mail.label(Calls.current));
            // Loss of the process or a reboot. A retained reference must fail.
            UsbTrial.live=null;
            assertFalse(Voicemail.ready());
            assertTrue(previous.missing(true).contains("Voicemail is off"));
            assertEquals("",Calls.service.mail.label(Calls.current));
            assertFalse(Calls.service.answerForMail(Calls.current));
            assertEquals(0,line.answered);assertEquals(0,line.rejected);
            assertEquals(Call.STATE_RINGING,line.state);
            assertNotSame(old,ready(new Lender()));
            assertTrue(previous.missing(true).contains("Voicemail is off"));
        }finally{UsbTrial.live=null;}
    }
    /** On the emulator, Android gave some new calls only the older audio state and sent the endpoints seconds later. */
    @Test public void earpieceIsConfirmedBeforeAndroidSendsItsEndpoints(){
        Line line=incoming();
        Calls service=Calls.service;
        CallOutputs out=service.outputs;
        int both=android.telecom.CallAudioState.ROUTE_EARPIECE|android.telecom.CallAudioState.ROUTE_SPEAKER;
        out.modern=false;
        out.audio(new android.telecom.CallAudioState(false,android.telecom.CallAudioState.ROUTE_EARPIECE,both));
        assertEquals(android.telecom.CallEndpoint.TYPE_EARPIECE,DeviceChecks.endpoint(out));
        CallPlan plan=new CallPlan(service,Calls.current);
        assertTrue(plan.current(service));
        // The endpoints arrive while voicemail has the call. It is still the same earpiece.
        android.telecom.CallEndpoint ear=new android.telecom.CallEndpoint("Earpiece",
            android.telecom.CallEndpoint.TYPE_EARPIECE,new android.os.ParcelUuid(java.util.UUID.randomUUID()));
        android.telecom.CallEndpoint speaker=new android.telecom.CallEndpoint("Speaker",
            android.telecom.CallEndpoint.TYPE_SPEAKER,new android.os.ParcelUuid(java.util.UUID.randomUUID()));
        service.onAvailableCallEndpointsChanged(java.util.Arrays.asList(ear,speaker));
        assertTrue(out.modern);assertTrue("list only",plan.current(service));
        service.onCallEndpointChanged(ear);assertTrue("list and current",plan.current(service));
        service.onCallEndpointChanged(speaker);assertFalse("moved to the speaker",plan.current(service));
        // The speaker, an unknown route and Bluetooth without its own identity stay refused.
        out.modern=false;
        for(int route:new int[]{android.telecom.CallAudioState.ROUTE_SPEAKER,android.telecom.CallAudioState.ROUTE_BLUETOOTH}){
            out.audio(new android.telecom.CallAudioState(false,route,both|android.telecom.CallAudioState.ROUTE_BLUETOOTH));
            assertEquals(0,DeviceChecks.endpoint(out));assertEquals("",DeviceChecks.output(out));
        }
        android.telecom.CallEndpoint car=new android.telecom.CallEndpoint("Car",
            android.telecom.CallEndpoint.TYPE_BLUETOOTH,new android.os.ParcelUuid(java.util.UUID.randomUUID()));
        service.onAvailableCallEndpointsChanged(java.util.Arrays.asList(ear,car));
        assertEquals("Bluetooth is not guessed from its type",0,DeviceChecks.endpoint(out));
        assertEquals(0,line.answered);
    }
    @Test public void newBluetoothEndpointCannotInheritCallPlan(){
        Line line=incoming();
        Calls service=Calls.service;
        CallOutputs out=service.outputs;
        android.telecom.CallEndpoint first=new android.telecom.CallEndpoint("Headset",
            android.telecom.CallEndpoint.TYPE_BLUETOOTH,new android.os.ParcelUuid(java.util.UUID.randomUUID()));
        android.telecom.CallEndpoint second=new android.telecom.CallEndpoint("Headset",
            android.telecom.CallEndpoint.TYPE_BLUETOOTH,new android.os.ParcelUuid(java.util.UUID.randomUUID()));
        out.active=CallOutputs.Modern.option(first);out.options.add(out.active);out.modern=true;
        CallPlan plan=new CallPlan(service,Calls.current);
        assertTrue(plan.current(service));
        out.options.clear();
        assertFalse(plan.current(service));
        out.active=CallOutputs.Modern.option(second);out.options.add(out.active);
        assertFalse(plan.current(service));
        out.pending=out.active;
        assertEquals(0,DeviceChecks.endpoint(out));
        assertEquals(0,line.answered);
    }
    @Test public void twentyCallsInOneSession()throws Exception{
        try{
            Lender lender=new Lender();
            UsbTrial test=ready(lender);
            for(int i=0;i<20;i++){
                Line line=incoming();Calls service=Calls.service;headset(service);
                Call call=Calls.current;
                try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                    Voicemail owner=send(host.get());
                    assertEquals("call "+i,1,line.answered);
                    CallPermit permit=test.permit();
                    owner.cancel();
                    assertSame(CallPermit.Stage.DONE,permit.stage);
                    assertEquals(1,line.disconnected);
                }
                service.onCallRemoved(call);
                assertTrue("still ready after call "+i,test.ready());
                assertEquals(0,lender.held);
            }
            assertEquals(20,test.session.calls);
            assertEquals(lender.opened,lender.closed);
        }finally{UsbTrial.live=null;}
    }
    @Test public void secondCallEndsTheFirstAndKeepsRinging()throws Exception{
        try{
            UsbTrial test=ready(new Lender());
            Line first=incoming();Calls service=Calls.service;headset(service);
            try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                send(host.get());
                assertEquals(1,first.answered);
                Call second=Shadow.newInstanceOf(Call.class);
                Line waiting=Shadow.extract(second);
                waiting.details=first.details;
                service.onCallAdded(second);
                assertEquals(1,first.disconnected);
                assertEquals(0,waiting.answered);assertEquals(0,waiting.rejected);
                assertEquals(Call.STATE_RINGING,waiting.state);
                assertSame(CallPermit.Stage.DONE,test.permit().stage);
                assertTrue(test.ready());
            }
        }finally{UsbTrial.live=null;}
    }
    @Test public void lockedScreenOffStillAnswersAndStays()throws Exception{
        try{
            UsbTrial test=ready(new Lender());
            Application app=RuntimeEnvironment.getApplication();
            Shadows.shadowOf(app.getSystemService(android.app.KeyguardManager.class)).setIsDeviceLocked(true);
            Line line=incoming();headset(Calls.service);
            try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                Voicemail owner=send(host.get());
                assertEquals(1,line.answered);
                // The screen switching off no longer ends voicemail.
                host.pause().stop();
                assertTrue(owner.owns(Calls.current));
                assertSame(CallPermit.Stage.RUNNING,test.permit().stage);
                assertEquals(2804,TrialStatus.status(app));
                owner.cancel();
            }
        }finally{UsbTrial.live=null;}
    }
    @Test public void answerAlwaysWinsAndTheSessionStays()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            flush();
            Main m=host.get();m.mail.ready=true;m.mail.failed=false;
            UsbTrial test=ready(new Lender());
            VoicemailScreens.opened(m);
            assertEquals(2803,TrialStatus.status(m));
            host.pause();advance(1600);
            Line line=incoming();
            Calls.service.onCallAdded(Calls.current);
            assertEquals(1,Calls.service.active.size());
            Calls.service.respond(Calls.current,true,null);
            assertEquals(1,line.answered);
            assertFalse(Calls.service.answerForMail(Calls.current));
            assertSame(SessionPermit.Stage.READY,test.session.stage);
            assertNull(test.permit());
        }finally{UsbTrial.live=null;}
    }
    /** One ringing call with automatic voicemail on. Library work waits until the test says so. */
    private static final class Unanswered implements AutoCloseable {
        final java.util.concurrent.CountDownLatch library=new java.util.concurrent.CountDownLatch(1);
        final Lender lender=new Lender();
        final UsbTrial test;
        Line line;Calls service;Call call;Voicemail owner;
        Unanswered(Integer delay){
            test=ready(lender);
            android.content.SharedPreferences.Editor edit=phone().getSharedPreferences("iris",0).edit();
            if(delay!=null)edit.putBoolean("autoAnswer",true).putInt("autoAnswerDelay",delay);
            edit.commit();
            MailStore.IO.execute(()->{
                try{library.await();}catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            });
        }
        Unanswered ring(){
            line=incoming();service=Calls.service;call=Calls.current;headset(service);
            owner=(Voicemail)service.mail;
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            return this;
        }
        void wait(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));}
        CallPlan pending(){return ReflectionHelpers.getField(owner,"pending");}
        /** Delivers the library's answer the way the worker would. */
        void deliver(Session.Choice choice){
            CallPlan plan=pending();
            assertNotNull(plan);
            DeviceChecks checks=new DeviceChecks(service,call);
            assertTrue(owner.authorize(checks,plan,choice));
            owner.validated(ReflectionHelpers.getField(owner,"quiet"),plan,choice,null,checks);
        }
        /** Nothing picked the call up, and it is still the owner's to answer. */
        void rings(){
            assertEquals(0,line.answered);assertEquals(0,line.rejected);assertEquals(0,line.disconnected);
            assertEquals(Call.STATE_RINGING,line.state);
            assertNull(pending());assertFalse(owner.owns(call));
        }
        @Override public void close()throws Exception{
            library.countDown();flush();UsbTrial.live=null;
        }
    }
    @Test public void automaticVoicemailIsOffUntilChosen()throws Exception{
        try(Unanswered u=new Unanswered(null).ring()){
            u.wait(60000);
            u.rings();
        }
    }
    @Test public void automaticVoicemailWaitsForTheChosenDelay()throws Exception{
        for(int[] delay:new int[][]{{10,10},{15,15},{20,20},{25,25},{7,20}}){
            try(Unanswered u=new Unanswered(delay[0]).ring()){
                u.wait(delay[1]*1000-500);
                u.rings();
                u.wait(500);
                assertNotNull("after "+delay[1],u.pending());
                assertEquals(0,u.line.answered);
                u.deliver(greeting());
                assertEquals(1,u.line.answered);
                assertTrue(u.owner.owns(u.call));
                u.owner.cancel();
                u.service.onCallRemoved(u.call);
                assertTrue(u.test.ready());assertEquals(0,u.lender.held);
            }
        }
    }
    @Test public void automaticVoicemailAnswersALockedPhone()throws Exception{
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(android.app.KeyguardManager.class)).setIsDeviceLocked(true);
        try(Unanswered u=new Unanswered(10).ring()){
            u.wait(10000);
            u.deliver(greeting());
            assertEquals(1,u.line.answered);
        }
    }
    @Test public void ownerAndCallerBeatTheTimer()throws Exception{
        for(String how:new String[]{"answer","decline","hangup","second","off","session","applock","tap"}){
            try(Unanswered u=new Unanswered(10).ring()){
                u.wait(9999);
                Call target=u.call;
                if(how.equals("answer"))u.service.respond(target,true,null);
                if(how.equals("decline"))u.service.respond(target,false,null);
                if(how.equals("hangup")){u.line.state=Call.STATE_DISCONNECTED;u.service.onCallRemoved(target);}
                if(how.equals("second")){
                    Call second=Shadow.newInstanceOf(Call.class);
                    Line waiting=Shadow.extract(second);waiting.details=u.line.details;
                    u.service.onCallAdded(second);
                    u.wait(30000);
                    assertEquals(0,waiting.answered);
                }
                if(how.equals("off"))phone().getSharedPreferences("iris",0).edit().putBoolean("autoAnswer",false).commit();
                if(how.equals("session"))u.test.session.end("Android session connection was lost");
                if(how.equals("applock"))phone().getSharedPreferences("iris",0).edit().putBoolean("privateLock",true).commit();
                if(how.equals("tap")){
                    // Send, then cancel: the owner wants this one to ring.
                    u.owner.request((CallScreen)ReflectionHelpers.getField(u.owner,"quiet"),target);
                    if(u.pending()!=null)u.owner.request((CallScreen)ReflectionHelpers.getField(u.owner,"quiet"),target);
                    phone().getSharedPreferences("iris",0).edit().putBoolean("privateLock",false).commit();
                }
                u.wait(30000);
                assertNull(how,u.pending());assertFalse(how,u.owner.owns(target));
                assertEquals(how,how.equals("answer")?1:0,u.line.answered);
                assertEquals(how,0,u.line.disconnected);
            }finally{phone().getSharedPreferences("iris",0).edit().clear().commit();}
        }
    }
    @Test public void answerAtTheLastMomentTakesTheCall()throws Exception{
        for(boolean requested:new boolean[]{false,true}){
            try(Unanswered u=new Unanswered(10).ring()){
                u.line.slow=true;
                u.wait(10000);
                // Before and after voicemail has asked Telecom to answer.
                if(requested)u.deliver(greeting());
                u.service.respond(u.call,true,null);
                assertEquals(requested?2:1,u.line.answered);
                assertEquals(0,u.line.disconnected);
                assertFalse(u.owner.owns(u.call));assertNull(u.pending());
                u.line.state=Call.STATE_ACTIVE;
                u.owner.changed();u.wait(10000);
                assertEquals(0,u.line.disconnected);
                assertTrue(u.test.ready());assertEquals(0,u.lender.held);
            }
        }
    }
    @Test public void answerWhileTheRouteIsCheckedKeepsTheCall()throws Exception{
        try(Unanswered u=new Unanswered(10).ring()){
            u.wait(10000);u.deliver(greeting());
            u.wait(100);
            assertEquals(Call.STATE_ACTIVE,u.line.state);
            u.service.respond(u.call,true,null);
            assertEquals(1,u.line.answered);assertEquals(0,u.line.disconnected);
            assertFalse(u.owner.owns(u.call));
            u.wait(10000);
            assertEquals(0,u.line.disconnected);assertTrue(u.test.ready());
        }
    }
    @Test public void declineAtTheLastMomentEndsTheCall()throws Exception{
        try(Unanswered u=new Unanswered(10).ring()){
            u.line.slow=true;
            u.wait(10000);u.deliver(greeting());
            u.service.respond(u.call,false,null);
            assertEquals(1,u.line.answered);
            assertTrue(u.line.disconnected>0);
            assertFalse(u.owner.owns(u.call));
            assertTrue(u.test.ready());assertEquals(0,u.lender.held);
        }
    }
    @Test public void secondCallAtTheLastMomentWins()throws Exception{
        try(Unanswered u=new Unanswered(10).ring()){
            u.line.slow=true;
            u.wait(10000);u.deliver(greeting());
            Call second=Shadow.newInstanceOf(Call.class);
            Line waiting=Shadow.extract(second);waiting.details=u.line.details;
            u.service.onCallAdded(second);
            assertEquals(1,u.line.disconnected);
            u.wait(30000);
            assertEquals(0,waiting.answered);assertEquals(0,waiting.rejected);
            assertEquals(Call.STATE_RINGING,waiting.state);
        }
    }
    @Test public void automaticVoicemailNeedsADisclosedGreeting()throws Exception{
        try(Unanswered u=new Unanswered(10).ring()){
            u.wait(10000);
            app.iris.domain.Catalog.Greeting g=new app.iris.domain.Catalog.Greeting();
            g.audio="fixture";
            u.deliver(new Session.Choice(g,""));
            u.rings();
        }
    }
    @Test public void missingGreetingLeavesTheCallRinging()throws Exception{
        try(Unanswered u=new Unanswered(10).ring()){
            u.wait(10000);
            // The real library work runs. There is no greeting, and no Keystore to open one with.
            u.library.countDown();flush();flush();
            u.rings();
            assertTrue(u.test.ready());
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void voicemailPageGuidesAndSetsAutomaticAnswer()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            flush();
            Main m=host.get();
            assertTrue(java.util.Arrays.asList(VoicemailScreens.permissions(m))
                .contains(android.Manifest.permission.READ_PHONE_NUMBERS));
            phone();
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
                android.Manifest.permission.CALL_PHONE,android.Manifest.permission.POST_NOTIFICATIONS);
            assertEquals(0,VoicemailScreens.permissions(m).length);
            m.mail.lock.open=true;m.mail.ready=true;m.mail.failed=false;m.tab=0;m.render();
            View root=m.getWindow().getDecorView();
            assertNotNull(find(root,"Off. Calls keep ringing."));assertNotNull(find(root,"Greeting, Record one"));
            assertNotNull(find(root,"When, Always"));assertNotNull(find(root,"Who, Everyone"));
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            snapshot(root,"voicemail-card");
            assertFalse(m.prefs.getBoolean("autoAnswer",false));
            // Turning it on opens the first thing that is missing.
            toggle(root).performClick();
            assertTrue(m.prefs.getBoolean("autoAnswer",false));assertFalse(toggle(root).isChecked());
            assertNotNull(find(root,"Not working yet. There is no greeting yet."));assertNotNull(find(root,"Record a greeting"));
            assertNotNull("the recorder is open",m.recorder.name);
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            VoicemailScreens.chooseWhen(m);
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),1);
            assertTrue(find(root,"When, Until "+android.text.format.DateFormat.getTimeFormat(m)
                .format(new java.util.Date(m.prefs.getLong("autoAnswerUntil",0))))!=null);
            // The hour is over: off, and turning it on again means always.
            AnswerPlan.save(m.prefs,app.iris.domain.AnswerTimes.limited(1,2));m.render();
            assertNotNull(find(root,"Off. Calls keep ringing."));assertFalse(AnswerPlan.wanted(m.prefs));
            toggle(root).performClick();assertTrue(AnswerPlan.now(m.prefs));assertNotNull(find(root,"When, Always"));
            VoicemailScreens.automatic(m);
            ShadowAlertDialog.getLatestAlertDialog().getListView().performItemClick(null,2,2);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(20,m.prefs.getInt("autoAnswerDelay",0));
        }
    }
    /** What a friend sees first. It must not say that voicemail is impossible or ask for Developer options to be off. */
    @Test public void firstStepsOfTheDeviceBuildAreShortAndLeadToVoicemail()throws Exception{
        phone();
        android.content.Intent launch=new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class,launch).setup()){
            Main m=host.get();flush();
            m.mail.lock.open=true;m.mail.ready=true;m.mail.failed=false;
            m.prefs.edit().putInt(PhoneSetup.KEY,0).commit();m.guide.open();
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            for(int i=1;i<=4;i++){
                View page=d.getWindow().getDecorView();
                assertNotNull("step "+i,find(page,"IRIS    /    "+i+" OF 4"));
                for(String wrong:new String[]{"Developer Options off","No supported","restricts"})assertFalse(wrong,words(page).contains(wrong));
                if(i<4)d.getButton(-1).performClick();
            }
            assertNotNull(find(d.getWindow().getDecorView(),"Calls are ready"));
            click(d.getWindow().getDecorView(),"Set up voicemail");flush();
            assertFalse(m.guide.showing());assertEquals(0,m.tab);
            assertTrue(m.prefs.getBoolean("autoAnswer",false));
        }
    }
    private static String words(View root){
        if(root instanceof TextView)return ((TextView)root).getText()+"\n";
        StringBuilder all=new StringBuilder();
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)all.append(words(((ViewGroup)root).getChildAt(i)));
        return all.toString();
    }
    /** Outside the chosen times nothing is armed and the phone simply rings. */
    @Test public void outsideTheChosenTimesItRings()throws Exception{
        for(app.iris.domain.AnswerTimes never:new app.iris.domain.AnswerTimes[]{
                app.iris.domain.AnswerTimes.weekly(0,0,0),app.iris.domain.AnswerTimes.limited(1,2)}){
            AnswerPlan.save(phone().getSharedPreferences("iris",0),never);
            try(Unanswered u=new Unanswered(10).ring()){
                u.wait(30000);
                assertNull(u.pending());assertEquals(0,u.line.answered);assertEquals(Call.STATE_RINGING,u.line.state);
            }
        }
        // The time ends while the phone rings.
        AnswerPlan.save(phone().getSharedPreferences("iris",0),app.iris.domain.AnswerTimes.always());
        try(Unanswered u=new Unanswered(10).ring()){
            u.wait(5000);
            AnswerPlan.save(phone().getSharedPreferences("iris",0),app.iris.domain.AnswerTimes.limited(1,2));
            u.wait(30000);assertEquals(0,u.line.answered);
        }
    }
    @Test public void readySessionSheetLetsTheScreenSleep()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            flush();
            Main m=host.get();m.mail.ready=true;m.mail.failed=false;
            phone();
            UsbTrial test=new UsbTrial();test.ticket="123456";test.attach(m);
            test.session=new SessionPermit(UsbTrial.now());
            UsbTrial.live=test;
            VoicemailScreens.opened(m);
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            int keep=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            assertTrue((dialog.getWindow().getAttributes().flags & keep)!=0);
            assertTrue(test.session.approve(UsbTrial.now()));
            assertTrue(test.session.check(new Lender(),UsbTrial.now()));
            advance(1100);
            assertEquals(0,dialog.getWindow().getAttributes().flags & keep);
        }finally{UsbTrial.live=null;}
    }
    @Test public void redactedTimeline()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        try{
            UsbTrial test=ready(new Lender());
            test.report=new TrialReport(app,test);
            test.session.observe(test.report::event);
            test.event("Voicemail session started");
            test.event("private fixture 654321");
            test.report.mark("Beep completed");
            test.report.mark("First authorized frame");
            test.session.end("Android session connection was lost");
            String detail=TestPanel.diagnostics(new DeviceChecks(app),test);
            assertTrue(detail.contains("Ready for the next call · No"));
            assertTrue(detail.contains("Session · ENDED"));
            assertFalse(detail.contains("123456"));
            String history=test.report.lines();
            assertTrue(history.contains("handoff") && history.contains("UTC"));
            assertTrue(test.report.lastFailure.contains("connection was lost"));
            assertFalse(history.contains("fixture"));assertFalse(history.contains("654321"));
            TrialReport.IO.submit(()->{}).get();
            assertTrue(TrialReport.store(app).getBoolean("ended",false));
            UsbTrial.live=null;
            assertNull(test.session.call(UsbTrial.now(),1,true));
        }finally{UsbTrial.live=null;TrialReport.store(app).edit().clear().commit();}
    }
    private static java.util.List<String> actions(android.app.Notification note){
        java.util.List<String> out=new java.util.ArrayList<>();
        if(note.actions!=null)for(android.app.Notification.Action a:note.actions)out.add(a.title.toString());
        return out;
    }
    private static android.app.Notification posted(int id){
        return Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(android.app.NotificationManager.class)).getNotification(id);
    }
    @Test public void ringingNotificationAnswersAndDeclines(){
        Line line=incoming();
        Calls.service.update(false);
        assertEquals(java.util.Arrays.asList("Decline","Answer"),actions(posted(11)));
        state(line,Call.STATE_ACTIVE);
        assertEquals(java.util.Collections.singletonList("End call"),actions(posted(11)));
    }
    @Test public void oneMissedCallNotice(){
        Application app=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=app.getSharedPreferences("iris",0);
        prefs.edit().putBoolean("replyEnabled",true).commit();
        MissedCalls.missed(app,"+919876543210",false,null);
        assertNull("The draft reminder must not double the missed notice",posted(MissedCalls.NOTICE));
        new MissedNotice().onReceive(app,new android.content.Intent(android.telecom.TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION)
            .putExtra(android.telecom.TelecomManager.EXTRA_NOTIFICATION_COUNT,1)
            .putExtra(android.telecom.TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER,"+919876543210"));
        assertEquals(java.util.Arrays.asList("Call back","Message","Draft"),actions(posted(MissedNotice.ID)));
        assertEquals(android.app.Notification.VISIBILITY_PRIVATE,posted(MissedNotice.ID).visibility);
        MissedNotice.show(app,2,null);
        assertTrue(actions(posted(MissedNotice.ID)).isEmpty());
        MissedNotice.show(app,0,null);
        assertNull(posted(MissedNotice.ID));
        // A declined call is not a missed one to Android, so it keeps the draft reminder.
        MissedCalls.missed(app,"+919876543210",true,null);
        assertNotNull(posted(MissedCalls.NOTICE));
    }
    @Test public void quickRepliesCanBeReworded(){
        android.content.SharedPreferences prefs=RuntimeEnvironment.getApplication().getSharedPreferences("iris",0);
        String usual=QuickReplies.list(prefs)[0];
        QuickReplies.set(prefs,0,"  Back in ten minutes.  ");
        assertEquals("Back in ten minutes.",QuickReplies.list(prefs)[0]);
        assertEquals(3,QuickReplies.list(prefs).length);
        QuickReplies.set(prefs,0,"");
        assertEquals(usual,QuickReplies.list(prefs)[0]);
    }
    @Test public void onlyTurningOverSilences(){
        int[] silenced={0};
        FlipSilence flip=new FlipSilence(RuntimeEnvironment.getApplication(),()->silenced[0]++);
        flip.tilt(-9.8f);flip.tilt(-9.8f);
        assertEquals("Already face down keeps ringing",0,silenced[0]);
        flip.tilt(9.8f);flip.tilt(0);flip.tilt(-9.8f);flip.tilt(-9.8f);
        assertEquals(1,silenced[0]);
    }
    private static org.json.JSONObject event(String id,String kind,long date){
        org.json.JSONObject e=new org.json.JSONObject();
        Rules.put(e,"id",id);Rules.put(e,"kind",kind);Rules.put(e,"date",date);
        return e;
    }
    @Test public void recentsGroupFilterAndDelete()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();
            long noon=java.time.LocalDate.of(2026,12,22).atTime(12,0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
            org.json.JSONArray stored=new org.json.JSONArray()
                .put(event("+919876543210","Missed",noon+3000)).put(event("+919876543210","Missed",noon+2000))
                .put(event("+919812345678","Incoming",noon+1000)).put(event("+919876543210","Missed",noon));
            m.prefs.edit().putString("events",stored.toString()).commit();
            java.util.List<org.json.JSONObject> all=new java.util.ArrayList<>();
            for(int i=0;i<stored.length();i++)all.add(stored.getJSONObject(i));
            RecentCalls.missedOnly=false;RecentCalls.search="";
            java.util.List<org.json.JSONObject> rows=RecentCalls.shown(m,all);
            assertEquals(3,rows.size());
            assertEquals(2,rows.get(0).optInt("count",1));
            assertFalse("Grouping leaves stored history alone",all.get(0).has("count"));
            RecentCalls.missedOnly=true;
            assertEquals(1,RecentCalls.shown(m,all).size());
            RecentCalls.missedOnly=false;RecentCalls.search="12345";
            assertEquals(1,RecentCalls.shown(m,all).size());
            RecentCalls.search="";
            RecentCalls.delete(m,rows.get(0));
            org.json.JSONArray left=new org.json.JSONArray(m.prefs.getString("events","[]"));
            assertEquals(2,left.length());
            assertEquals(noon+1000,left.getJSONObject(0).optLong("date"));
        }finally{RecentCalls.missedOnly=false;RecentCalls.search="";}
    }
    @Test public void heldDigitAssignsThenCalls()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();
            m.prefs.edit().putStringSet("people",new java.util.HashSet<>(java.util.Collections.singleton("+919876543210")))
                .putString("name+919876543210","Test friend").commit();
            SpeedDial.press(m,2);
            AlertDialog choose=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(choose.isShowing());
            selectRow(choose,0);
            assertEquals("+919876543210",SpeedDial.number(m,2));
            SpeedDial.choose(m,2);
            selectRow(ShadowAlertDialog.getLatestAlertDialog(),0);
            assertEquals("",SpeedDial.number(m,2));
        }
    }
    @Test public void phoneContactsMatchNamesAndIndianNumbers()throws Exception{
        assertEquals("This phone",PhoneDirectory.account(null,null));
        assertEquals("Google · friend@example.com",PhoneDirectory.account("friend@example.com","com.google"));
        PhoneDirectory.Person person=new PhoneDirectory.Person();
        person.name="Test Friend";person.numbers.put("9876543210","+91 98765-43210");person.accounts.add("This phone");
        person.work="Engineer, Example";person.birthday="2000-01-02";person.note="Synthetic";
        assertTrue(PhoneDirectory.matches(person,"friend"));
        assertTrue(PhoneDirectory.matches(person,"98765 43210"));
        assertTrue(PhoneDirectory.matches(person,"+91"));
        assertFalse(PhoneDirectory.matches(person,"12345"));
        assertFalse(PhoneDirectory.matches(person,"stranger"));
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();
            AlertDialog list=PhoneContacts.show(m,java.util.Collections.singletonList(person));
            assertNotNull(find(list.getWindow().getDecorView(),"Test Friend"));
            PhoneContacts.details(m,person);
            View details=ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();
            for(String label:new String[]{"Call","Text","Work · Engineer, Example","Birthday · 2000-01-02","Note · Synthetic","From This phone"})
                assertNotNull(label,find(details,label));
        }
    }
    /** Synthetic contacts. Some have no name, some a damaged or refused picture, as real address books do. */
    public static class Book extends android.content.ContentProvider {
        static final int SIZE=2000;
        static final java.util.concurrent.atomic.AtomicInteger opened=new java.util.concurrent.atomic.AtomicInteger();
        static volatile boolean mainThread;
        static volatile byte[] picture;
        static String number(int i){return "+9198"+(10000000+i);}
        static String photo(int i){return i%2==0?"content://com.android.contacts/fixture/"+i:null;}
        static String called(int i){return i%7==3?null:i%7==5?"   ":"Person "+(10000+i);}
        @Override public boolean onCreate(){return true;}
        @Override public android.database.Cursor query(android.net.Uri uri,String[] columns,String where,String[] args,String order){
            if(Looper.myLooper()==Looper.getMainLooper())mainThread=true;
            android.database.MatrixCursor out=new android.database.MatrixCursor(columns);
            String path=uri.getPath();
            if(path.startsWith("/phone_lookup/")){
                String asked=uri.getLastPathSegment();
                for(int i=0;i<SIZE;i++)if(number(i).equals(asked)){row(out,columns,i);break;}
            }else if(path.startsWith("/raw_contacts"))for(int i=0;i<SIZE;i++)row(out,columns,i);
            else for(int i=0;i<SIZE;i++)row(out,columns,i);
            return out;
        }
        private static void row(android.database.MatrixCursor out,String[] columns,int i){
            android.database.MatrixCursor.RowBuilder row=out.newRow();
            for(String c:columns)switch(c){
                case "display_name":row.add(called(i));break;
                case "data1":case "number":row.add(number(i));break;
                case "photo_uri":case "photo_thumb_uri":row.add(photo(i));break;
                case "mimetype":row.add("vnd.android.cursor.item/phone_v2");break;
                case "account_name":case "account_type":row.add(null);break;
                default:row.add(String.valueOf(i+1));
            }
        }
        @Override public android.os.ParcelFileDescriptor openFile(android.net.Uri uri,String mode)throws java.io.FileNotFoundException{
            if(Looper.myLooper()==Looper.getMainLooper())mainThread=true;
            opened.incrementAndGet();
            int i=Integer.parseInt(uri.getLastPathSegment());
            // Contact providers really do throw these from another process.
            if(i%10==2)throw new SecurityException("refused");
            if(i%10==4)throw new IllegalStateException("closed");
            if(i%10==6)throw new java.io.FileNotFoundException();
            try{
                java.io.File file=java.io.File.createTempFile("portrait",".png");file.deleteOnExit();
                java.nio.file.Files.write(file.toPath(),i%10==8?new byte[]{1,2,3}:picture);
                return android.os.ParcelFileDescriptor.open(file,android.os.ParcelFileDescriptor.MODE_READ_ONLY);
            }catch(java.io.IOException e){throw new java.io.FileNotFoundException();}
        }
        @Override public String getType(android.net.Uri uri){return "image/png";}
        @Override public android.net.Uri insert(android.net.Uri uri,ContentValues values){return null;}
        @Override public int delete(android.net.Uri uri,String where,String[] args){return 0;}
        @Override public int update(android.net.Uri uri,ContentValues values,String where,String[] args){return 0;}
        static byte[] png(int color)throws Exception{
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888);
            b.eraseColor(color);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            assertTrue(b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));return out.toByteArray();
        }
        static void open()throws Exception{
            picture=png(0xff2040c0);opened.set(0);mainThread=false;
            Robolectric.setupContentProvider(Book.class,"com.android.contacts");
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_CONTACTS);
        }
    }
    static void until(String what,java.util.function.BooleanSupplier done)throws Exception{
        long end=System.currentTimeMillis()+15000;
        while(!done.getAsBoolean()){
            assertTrue(what,System.currentTimeMillis()<end);
            Thread.sleep(5);Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }
    private static android.graphics.Bitmap pictured(View v){
        if(v instanceof android.widget.ImageView){
            android.graphics.drawable.Drawable d=((android.widget.ImageView)v).getDrawable();
            return d instanceof android.graphics.drawable.BitmapDrawable?((android.graphics.drawable.BitmapDrawable)d).getBitmap():null;
        }
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            android.graphics.Bitmap b=pictured(((ViewGroup)v).getChildAt(i));if(b!=null)return b;
        }
        return null;
    }
    /** A provider that refuses a picture used to take the app down, because the row decoded it on the main thread. */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void refusedContactPicturesDoNotCrashTheList()throws Exception{
        Book.open();
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();
            java.util.List<PhoneDirectory.Person> people=new java.util.ArrayList<>();
            for(int i=0;i<60;i++){
                PhoneDirectory.Person p=new PhoneDirectory.Person();
                p.name=Book.called(i)==null?"":Book.called(i);p.numbers.put(Book.number(i),Book.number(i));
                if(Book.photo(i)!=null)p.photo=Book.photo(i);
                people.add(p);
            }
            AlertDialog list=PhoneContacts.show(m,people);
            until("a good picture arrives",()->pictured(sheetView(list))!=null);
            until("every picture was tried",()->Book.opened.get()>=30);
            assertFalse("pictures or contacts were read on the main thread",Book.mainThread);
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void importsTwoThousandContactsThroughRotation()throws Exception{
        Book.open();
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).commit();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            flush();
            Main m=host.get();m.open(1);
            // Rotate while the phone's contacts are still being read.
            m.importer.read();host.recreate();
            Main turned=host.get();assertNotSame(m,turned);
            AlertDialog[] sheet={null};
            until("the list returns",()->{sheet[0]=ShadowAlertDialog.getLatestAlertDialog();return sheet[0]!=null&&sheet[0].isShowing()&&sheet[0].getListView()!=null&&sheet[0].getListView().getCount()==Book.SIZE;});
            for(int i:new int[]{0,3,5,1999})sheet[0].getListView().setItemChecked(i,true);
            assertTrue(labels(sheet[0]).get(3).startsWith(Book.number(3)));
            // Rotate again with four rows chosen.
            AlertDialog before=sheet[0];host.recreate();
            assertFalse("no window is left behind",before.isShowing());
            until("the choice returns",()->{sheet[0]=ShadowAlertDialog.getLatestAlertDialog();return sheet[0]!=before&&sheet[0].isShowing()&&sheet[0].getListView()!=null;});
            assertEquals(4,sheet[0].getListView().getCheckedItemCount());
            sheet[0].getButton(-3).performClick();
            assertEquals(Book.SIZE,sheet[0].getListView().getCheckedItemCount());
            sheet[0].getButton(-1).performClick();flush();
            Main last=host.get();
            assertEquals(Book.SIZE,last.ids().size());
            layOut(last.stage);
            until("a contact picture in the list",()->pictured(last.contactList)!=null);
            for(int i=0;i<4;i++){click(last.contactList,"Show more");layOut(last.stage);}
            host.recreate();flush();
            assertEquals(Book.SIZE,host.get().ids().size());
            assertFalse("pictures or contacts were read on the main thread",Book.mainThread);
            java.util.concurrent.atomic.AtomicReference<java.util.List<PhoneDirectory.Person>> people=new java.util.concurrent.atomic.AtomicReference<>();
            Thread reader=new Thread(()->people.set(PhoneDirectory.read(last,java.util.Collections.emptySet())));reader.start();reader.join(15000);
            assertEquals(Book.SIZE,people.get().size());
        }
    }
    /** Pages must stay quick with a large address book. The old code compared every call with every card, several times. */
    @Test public void recentsStayQuickWithManyCards()throws Exception{
        java.util.Set<String> cards=new java.util.HashSet<>();
        for(int i=0;i<Book.SIZE;i++)cards.add(Book.number(i));
        SharedPreferences prefs=RuntimeEnvironment.getApplication().getSharedPreferences("iris",0);
        prefs.edit().putStringSet("people",cards).commit();
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();
            assertSame(m.lookup("9810000042"),m.lookup("9810000042"));
            assertEquals(Book.number(42),m.lookup("9810000042"));
            cards.remove(Book.number(42));prefs.edit().putStringSet("people",new java.util.HashSet<>(cards)).commit();
            assertEquals("a changed set is noticed","9810000042",m.lookup("9810000042"));
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void phonePictureShowsEverywhereAndIrisPhotoWins()throws Exception{
        Book.open();
        String id=Book.number(10);
        Application app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("iris",0).edit().putInt("motion",0)
            .putStringSet("people",new java.util.HashSet<>(java.util.Collections.singleton(id))).putString("name"+id,"Test Friend")
            .putString("events","[{\"id\":\""+id+"\",\"kind\":\"Missed\",\"date\":1000}]").commit();
        java.io.File own=new java.io.File(app.getFilesDir(),"p"+android.net.Uri.encode(id));
        for(int colour:new int[]{0xff2040c0,0xffc04020}){
            if(colour!=0xff2040c0)java.nio.file.Files.write(own.toPath(),Book.png(colour));
            try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
                flush();Main m=host.get();
                m.open(1);until("list",()->pictured(m.contactList)!=null);
                assertEquals(colour,pictured(m.contactList).getPixel(5,5));
                m.open(4);until("recents",()->pictured(m.page)!=null);
                assertEquals(colour,pictured(m.page).getPixel(5,5));
                m.tab=1;m.detail=id;m.render();until("contact page",()->pictured(m.page)!=null);
                assertEquals(colour,pictured(m.page).getPixel(5,5));
                View share=find(m.page,"Share contact");
                assertTrue(share.isClickable());assertTrue(share.performClick());
                assertNotNull(find(sheetView(ShadowAlertDialog.getLatestAlertDialog()),"Contact QR code"));
                ShadowAlertDialog.getLatestAlertDialog().dismiss();
            }
            Line line=incoming();
            ReflectionHelpers.setField(line.details,"mHandle",android.net.Uri.parse("tel:"+id));
            Calls.service.update(false);
            try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
                SignalTile card=ReflectionHelpers.getField(host.get(),"currentCard");
                until("call",()->card.portrait!=null);
                assertEquals(colour,card.portrait.getPixel(5,5));
            }
            assertFalse(Book.mainThread);
            resetCalls();
        }
        assertTrue(own.delete());
    }
    private static String named(View v){
        if(v.getContentDescription()!=null && v.getContentDescription().length()>0)return v.getContentDescription().toString();
        if(v instanceof TextView){
            CharSequence text=((TextView)v).getText();
            if(text.length()>0)return text.toString();
            CharSequence hint=((TextView)v).getHint();
            if(hint!=null)return hint.toString();
        }
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){String found=named(group.getChildAt(i));if(!found.isEmpty())return found;}
        }
        return "";
    }
    /** Collects controls that are too small, unnamed or whose text does not fit. */
    private static void audit(View v,String screen,java.util.List<String> faults){
        if(v.getVisibility()!=View.VISIBLE)return;
        float dp=v.getResources().getDisplayMetrics().density;
        if(v.isClickable() && v.getWidth()>0){
            String name=named(v);
            if(name.isEmpty())faults.add(screen+" · unnamed "+v.getClass().getSimpleName());
            if(v.getHeight()<47*dp || v.getWidth()<47*dp)
                faults.add(screen+" · small "+Math.round(v.getWidth()/dp)+"x"+Math.round(v.getHeight()/dp)+" "+name);
        }
        if(v instanceof TextView && !(v instanceof android.widget.EditText)){
            TextView text=(TextView)v;
            android.text.Layout layout=text.getLayout();
            if(layout!=null && text.getText().length()>0){
                int room=text.getHeight()-text.getCompoundPaddingTop()-text.getCompoundPaddingBottom();
                if(layout.getHeight()>room+2*dp)faults.add(screen+" · clipped height "+text.getText());
                for(int line=0;line<layout.getLineCount();line++)
                    if(layout.getEllipsisCount(line)>0){faults.add(screen+" · cut off "+text.getText());break;}
            }
        }
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)audit(group.getChildAt(i),screen,faults);
        }
    }
    private static void layOut(View root){
        float dp=root.getResources().getDisplayMetrics().density;
        for(int pass=0;pass<2;pass++){
            root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(320*dp),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Math.round(568*dp),View.MeasureSpec.EXACTLY));
            root.layout(0,0,root.getMeasuredWidth(),root.getMeasuredHeight());
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers="w320dp-h568dp-xhdpi",fontScale=1.3f)
    public void smallScreenLargeTextAudit()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).putInt("theme",3)
            .putStringSet("people",new java.util.HashSet<>(java.util.Collections.singleton("+919876543210")))
            .putString("name+919876543210","A contact with a rather long name indeed")
            .putString("events","[{\"id\":\"+919876543210\",\"kind\":\"Missed\",\"date\":1000}]").commit();
        java.util.List<String> faults=new java.util.ArrayList<>();
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            flush();
            Main m=host.get();
            String[] tabs={"inbox","contacts","keypad","status","recents","settings"};
            for(int tab=0;tab<6;tab++){
                m.tab=tab;m.detail=null;m.advanced=tab==5;m.render();layOut(m.stage);
                audit(m.stage,tabs[tab],faults);
            }
            m.tab=1;m.detail="+919876543210";m.render();layOut(m.stage);
            audit(m.stage,"contact",faults);
        }
        Line line=incoming();
        ReflectionHelpers.setField(line.details,"mConnectTimeMillis",System.currentTimeMillis()-5000);
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            layOut(host.get().stage);audit(host.get().stage,"ringing",faults);
            state(line,Call.STATE_ACTIVE);host.get().refresh();layOut(host.get().stage);
            audit(host.get().stage,"in call",faults);
        }
        assertTrue(String.join("\n",faults),faults.isEmpty());
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers="w320dp-h568dp-xhdpi")
    public void redrawKeepsTheReadersPlace()throws Exception{
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            flush();
            Main m=host.get();
            m.tab=5;m.render();layOut(m.stage);
            ((android.widget.ScrollView)m.page.getParent()).scrollTo(0,400);
            m.render();layOut(m.stage);
            assertEquals(400,((android.widget.ScrollView)m.page.getParent()).getScrollY());
            m.open(1);layOut(m.stage);
            m.open(5);layOut(m.stage);
            assertEquals(0,((android.widget.ScrollView)m.page.getParent()).getScrollY());
        }
    }
    @Test public void navigation() throws Exception {
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class).setup()){
            Main m=host.get();
            click(m.dock,"Keypad");assertEquals(2,m.tab);
            click(m.dock,"Contacts");assertEquals(1,m.tab);
            click(m.dock,"Calls");assertEquals(4,m.tab);
            for(String gone:new String[]{"Status","Inbox","People","Recents"})assertNull(gone,find(m.dock,gone));
            click(m.stage,"Settings");assertEquals(5,m.tab);
            assertNull("rare settings are folded",find(m.stage,"Status"));
            click(m.stage,"Advanced");
            click(m.stage,"Status");assertEquals(3,m.tab);
            m.onBackPressed();assertEquals(5,m.tab);
            click(m.stage,"Voicemail settings");
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            m.onBackPressed();assertEquals("back to where Settings was opened",4,m.tab);
            click(m.dock,"Voicemail");assertEquals(0,m.tab);
        }
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers="w390dp-h844dp-xhdpi")
    public void incomingCall() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("iris",0).edit().putInt("motion",0).apply();
        Line line=incoming();
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();
            // No session, so voicemail is dimmed and says so.
            assertNotNull(p.wheel.why[CallWheel.RIGHT]);
            snapshot(p.stage,"Iris-Incoming");
            p.onWindowFocusChanged(true);
            assertTrue(CallPlan.eligible(Calls.current));
            Calls.service.mail.request(p,Calls.current);
            assertNotNull(ShadowToast.getTextOfLatestToast());
            assertEquals(0,line.answered);assertEquals(0,line.rejected);
            assertEquals(Call.STATE_RINGING,line.state);
            choose(p,CallWheel.UP);Calls.service.update(false);
            assertTrue(p.talking);assertEquals(1,line.answered);
            assertNotNull(find(p.root,"Keypad"));
        }
        line=incoming();
        try(ActivityController<Phone> host=Robolectric.buildActivity(Phone.class).setup()){
            Phone p=host.get();choose(p,CallWheel.DOWN);
            assertEquals(1,line.rejected);assertEquals(0,line.answered);
        }
    }
    /** The library accepts any address, so Iris refuses before a single packet leaves. */
    @Test public void starterReachesOnlyThisPhone()throws Exception{
        LocalAdb adb=new LocalAdb(null);
        try(java.net.ServerSocket trap=new java.net.ServerSocket(0,5,java.net.InetAddress.getByName("127.0.0.2"))){
            trap.setSoTimeout(300);
            for(String other:new String[]{"127.0.0.2","localhost","192.168.1.20","example.com",null}){
                assertThrows(java.io.IOException.class,()->adb.connect(other,trap.getLocalPort()));
                assertThrows(java.io.IOException.class,()->adb.pair(other,trap.getLocalPort(),"123456"));
                assertThrows(IllegalArgumentException.class,()->adb.setHostAddress(other));
            }
            assertThrows(java.net.SocketTimeoutException.class,trap::accept);
        }
        // tools/adb-client.pro removes the methods that would connect to whatever the network announces.
        for(java.lang.reflect.Method m:io.github.muntashirakon.adb.AbsAdbConnectionManager.class.getMethods())
            assertFalse(m.toString(),m.getName().matches("autoConnect|connectTls|connectTcp"));
    }
    /** The emulator accepts every key, so a phone that turns Iris away is imitated here. */
    @Test public void refusedKeyIsNotAnOldPort()throws Exception{
        java.security.KeyPairGenerator g=java.security.KeyPairGenerator.getInstance("RSA");g.initialize(2048);
        java.security.KeyPair pair=g.generateKeyPair();
        AdbKey key=ReflectionHelpers.callConstructor(AdbKey.class,ReflectionHelpers.ClassParameter.from(java.security.PrivateKey.class,pair.getPrivate()),
            ReflectionHelpers.ClassParameter.from(java.security.cert.Certificate.class,java.security.cert.CertificateFactory.getInstance("X.509")
                .generateCertificate(new java.io.ByteArrayInputStream(AdbKey.sign(pair)))));
        java.util.concurrent.atomic.AtomicInteger asked=new java.util.concurrent.atomic.AtomicInteger();
        java.net.ServerSocket phone=new java.net.ServerSocket(0,5,java.net.InetAddress.getByName("127.0.0.1"));
        Thread turnsAway=new Thread(()->{
            try{while(true)try(java.net.Socket s=phone.accept()){asked.incrementAndGet();s.getInputStream().read(new byte[24]);}}
            catch(java.io.IOException closed){/* The end of the test. */}
        });
        turnsAway.setDaemon(true);turnsAway.start();
        int port=phone.getLocalPort();
        assertThrows(io.github.muntashirakon.adb.AdbPairingRequiredException.class,()->Starter.reach(new LocalAdb(key),port));
        assertEquals(2,asked.get());
        phone.close();
        assertFalse(Starter.reach(new LocalAdb(key),port));
    }
    @Test public void starterCertificateIsValid()throws Exception{
        java.security.KeyPairGenerator g=java.security.KeyPairGenerator.getInstance("RSA");g.initialize(2048);
        java.security.KeyPair pair=g.generateKeyPair();
        java.security.cert.X509Certificate made=(java.security.cert.X509Certificate)java.security.cert.CertificateFactory.getInstance("X.509")
            .generateCertificate(new java.io.ByteArrayInputStream(AdbKey.sign(pair)));
        made.verify(pair.getPublic());made.checkValidity();
        assertEquals(pair.getPublic(),made.getPublicKey());
        assertTrue(AdbKey.file(RuntimeEnvironment.getApplication()).getPath().contains("no_backup"));
    }
    private static Notification notice(Application app,int id){
        return Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(id);
    }
    /** Android keeps the time limit of a notice that is replaced, so the two must not share a number. */
    @Test public void failedStartKeepsItsNotice()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        SessionNotice.starting(app);
        assertNull(notice(app,SessionNotice.STATE));
        SessionNotice.notStarted(app,Starting.Problem.NO_WIFI.text);
        assertNull(notice(app,SessionNotice.STARTING));
        Notification stays=notice(app,SessionNotice.STATE);
        assertEquals(0,stays.getTimeoutAfter());
        assertEquals(Starting.Problem.NO_WIFI.text,String.valueOf(stays.extras.getCharSequence(Notification.EXTRA_TEXT)));
        assertNotNull(stays.getGroup());
        SessionNotice.on(app);
        assertNull(notice(app,SessionNotice.STATE));
    }
    @Test public void restartOfThePhoneIsExplainedOnlyToUsersOfVoicemail()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        new StarterReceiver().onReceive(app,new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertNull(notice(app,SessionNotice.STATE));
        app.getSharedPreferences("iris",0).edit().putBoolean("voicemailSessionUsed",true).commit();
        new StarterReceiver().onReceive(app,new Intent(Intent.ACTION_BOOT_COMPLETED));
        Notification said=notice(app,SessionNotice.STATE);
        assertEquals("Calls work normally. Voicemail needs Wi-Fi or a hotspot for about a minute.",
            String.valueOf(said.extras.getCharSequence(Notification.EXTRA_TEXT)));
        assertEquals("Turn on",String.valueOf(said.actions[0].title));
        // Not paired, so the button opens the guide. Main is open to other apps and never starts anything.
        assertEquals(1,said.actions.length);
    }
    @Test public void pairingCodeIsTypedInTheNotice()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        StarterReceiver.askForCode(app);
        Notification n=notice(app,StarterReceiver.PAIRING);
        assertEquals("code",n.actions[0].getRemoteInputs()[0].getResultKey());
        assertNotNull(n.getGroup());
        StarterReceiver.done(app);assertNull(notice(app,StarterReceiver.PAIRING));
    }
    /** An outside app may open this page. It must not be able to turn anything on. */
    @Test public void setupShowsOneStepAndStartsNothingByItself()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        try(ActivityController<Main> host=Robolectric.buildActivity(Main.class,new Intent(SessionNotice.FIX)).setup()){
            flush();
            AlertDialog guide=ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(guide);assertTrue(guide.isShowing());
            assertFalse(Starter.working);assertFalse(KeepOn.wanted(app));
            assertNull(notice(app,SessionNotice.STARTING));
        }
    }
}

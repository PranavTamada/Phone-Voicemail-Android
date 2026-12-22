package app.iris;

import android.app.AlertDialog;
import android.content.*;
import android.os.Looper;
import android.telecom.Call;
import android.view.*;
import android.widget.TextView;
import app.iris.domain.*;
import app.iris.data.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,35},qualifiers="w390dp-h844dp-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class OrdinaryViews {
    static Intent launch(){return Intent.makeMainActivity(new ComponentName(RuntimeEnvironment.getApplication(),Main.class));}
    static void settle()throws Exception{
        for(int i=0;i<3;i++){
            MailStore.IO.submit(()->{}).get(10,java.util.concurrent.TimeUnit.SECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }
    static boolean contains(View v,String label){
        if(v instanceof TextView && ((TextView)v).getText().toString().contains(label))return true;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)if(contains(group.getChildAt(i),label))return true;
        }
        return false;
    }
    static void page(AlertDialog d,String title){
        assertTrue(title,d.isShowing() && contains(d.getWindow().getDecorView(),title));
    }
    static void next(AlertDialog d)throws Exception{d.getButton(-1).performClick();settle();}
    static boolean click(View v,String label){
        if(v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v.performClick();
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)if(click(group.getChildAt(i),label))return true;
        }
        return false;
    }
    static void press(AlertDialog dialog,String label)throws Exception{
        assertTrue(label,click(dialog.getWindow().getDecorView(),label));settle();
    }
    @Test public void disabledDebuggingAndNoGrantOrSettingsChanges()throws Exception{
        // Only the Robolectric application environment. No device or installed apps involved.
        Context app=RuntimeEnvironment.getApplication();
        ContentResolver cr=app.getContentResolver();
        String[] keys={"development_settings_enabled","adb_enabled","adb_wifi_enabled"};
        for(String key:keys)android.provider.Settings.Global.putInt(cr,key,0);
        try(ActivityController<Main> activity=Robolectric.buildActivity(Main.class,launch()).setup()){
            Main m=activity.get();settle();
            AlertDialog guide=ShadowAlertDialog.getLatestAlertDialog();page(guide,"No computer");
            guide.getButton(-2).performClick();settle();
            m.checks.show();settle();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            page(d,"Phone diagnostics");page(d,"system access");
            press(d,"Check compatibility");press(d,"Review authorization requirements");
            page(ShadowAlertDialog.getLatestAlertDialog(),"banking");ShadowAlertDialog.getLatestAlertDialog().dismiss();
            press(d,"Voicemail availability");page(ShadowAlertDialog.getLatestAlertDialog(),"No standalone");
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            press(d,"Check greeting");ShadowAlertDialog.getLatestAlertDialog().dismiss();
            press(d,"Review last failure");page(ShadowAlertDialog.getLatestAlertDialog(),"Greeting ·");
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            press(d,"Copy Diagnostics");
            ClipData value=m.getSystemService(ClipboardManager.class).getPrimaryClip();
            String report=value.getItemAt(0).getText().toString();
            for(String field:new String[]{"Iris 0.33","Default dialer","Permissions","Last local failure",
                "Last cleanup","Active provider · None","Recording","Bluetooth","free disk","cellular delivery unverified"})
                assertTrue(field,report.contains(field));
            assertNull(Shadows.shadowOf(m).getLastRequestedPermission());
            assertNull(Shadows.shadowOf(m).getNextStartedActivity());
            assertFalse(Voicemail.testing());assertNull(Calls.current);
            for(String key:keys)assertEquals(0,android.provider.Settings.Global.getInt(cr,key,-1));
        }
    }
    @Test public void audioRemovalAndRoleChangeRefresh()throws Exception{
        try(ActivityController<Main> activity=Robolectric.buildActivity(Main.class).setup()){
            Main m=activity.get();settle();
            android.media.AudioDeviceInfo headset=org.robolectric.shadows.AudioDeviceInfoBuilder.newBuilder()
                .setType(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO).build();
            org.robolectric.shadows.ShadowAudioManager audio=Shadows.shadowOf(m.getSystemService(android.media.AudioManager.class));
            audio.addAvailableCommunicationDevice(headset,false);
            android.app.role.RoleManager roles=m.getSystemService(android.app.role.RoleManager.class);
            Shadows.shadowOf(roles).addHeldRole(android.app.role.RoleManager.ROLE_DIALER);
            m.checks.show();settle();
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();page(dialog,"Bluetooth call outputs · 1");
            press(dialog,"Inspect audio routes");page(ShadowAlertDialog.getLatestAlertDialog(),"Bluetooth call audio");
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            activity.pause();
            audio.removeAvailableCommunicationDevice(headset,true);
            Shadows.shadowOf(roles).removeHeldRole(android.app.role.RoleManager.ROLE_DIALER);
            activity.resume();settle();
            page(dialog,"Bluetooth call outputs · 0");
            assertFalse(Capabilities.inspect(m,m.mail).dialer);assertFalse(Voicemail.testing());
        }
    }
    @After public void clean(){Calls.current=null;Calls.service=null;}
    @Test public void launcherSetupAndReopenWithoutDebugging()throws Exception{
        assertFalse(Voicemail.device());
        try(ActivityController<Main> activity=Robolectric.buildActivity(Main.class,launch()).setup()){
            Main m=activity.get();settle();
            assertTrue(m.guide.showing());
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            page(d,"Welcome to Iris");next(d);page(d,"Set as default phone");
            next(d);page(d,"Call permissions");
            assertNull(Shadows.shadowOf(m).getLastRequestedPermission());
            next(d);page(d,"Device compatibility");
            assertTrue(contains(d.getWindow().getDecorView(),"system access"));
            assertFalse(contains(d.getWindow().getDecorView(),"Ready for voicemail"));
            assertEquals(3,m.prefs.getInt(PhoneSetup.KEY,-1));
            d.dismiss();
        }
        try(ActivityController<Main> activity=Robolectric.buildActivity(Main.class,launch()).setup()){
            Main m=activity.get();settle();
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();page(d,"Device compatibility");
            m.mail.vault=new Vault(java.nio.file.Files.createTempDirectory("iris-setup").toFile(),
                javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            m.mail.ready=true;m.mail.failed=false;m.mail.publish(m.mail.vault.load(),true);
            next(d);page(d,"Personalized greeting");page(d,"Record or import a greeting");
            page(d,"Voicemail preferences");
            d.getButton(-3).performClick();settle();page(d,"Device compatibility");
            next(d);page(d,"Personalized greeting");
            next(d);page(d,"Your setup summary");page(d,"system access");
            next(d);assertFalse(m.guide.showing());
        }
        try(ActivityController<Main> activity=Robolectric.buildActivity(Main.class,launch()).setup()){
            Main m=activity.get();settle();assertFalse(m.guide.showing());
            m.guide.open();assertTrue(m.guide.showing());
            ShadowAlertDialog.getLatestAlertDialog().getButton(-2).performClick();
            assertFalse(m.guide.showing());
        }
    }
    @Test public void dialIntentBypassesSetup()throws Exception{
        Intent i=new Intent(Intent.ACTION_DIAL,android.net.Uri.parse("tel:00000"));
        try(ActivityController<Main> activity=Robolectric.buildActivity(Main.class,i).setup()){
            Main m=activity.get();settle();assertFalse(m.guide.showing());assertEquals(2,m.tab);
        }
    }
    @Test public void ordinaryPreviewAndExportWithoutRoleOrSession()throws Exception{
        try(ActivityController<Main> activity=Robolectric.buildActivity(Main.class).setup()){
            Main m=activity.get();settle();
            assertFalse(m.isDialer());assertFalse(Voicemail.testing());
            Vault v=m.mail.vault=new Vault(java.nio.file.Files.createTempDirectory("iris-local").toFile(),
                javax.crypto.KeyGenerator.getInstance("AES").generateKey());
            Catalog c=v.load();Catalog.Greeting g=new Catalog.Greeting();g.name="private-fixture";
            short[] samples=new short[16000];java.util.Arrays.fill(samples,(short)400);
            try(PcmFile.Writer w=v.create(16000)){w.append(samples,samples.length);g.replace(w.finish(w.frames()).id,1000);}
            c.greetings.put(g.id,g);c.fallback=g.id;v.commit(c);
            m.mail.ready=true;m.mail.failed=false;m.mail.publish(c,true);
            Capabilities snapshot=Capabilities.inspect(m,m.mail);
            assertNull(snapshot.provider);assertTrue(snapshot.greetingOK);
            assertFalse(snapshot.report().contains(g.name));
            assertEquals(Capabilities.State.SYSTEM_AUTHORIZATION,snapshot.tx);
            assertEquals(Capabilities.State.SYSTEM_AUTHORIZATION,snapshot.rx);
            Diagnostics.show(m);settle();
            AlertDialog report=ShadowAlertDialog.getLatestAlertDialog();
            report.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();settle();
            ClipData clip=m.getSystemService(ClipboardManager.class).getPrimaryClip();
            assertTrue(clip.getDescription().getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE));
            String text=clip.getItemAt(0).getText().toString();
            assertTrue(text.contains("Native voicemail integration"));
            assertFalse(text.contains(g.name));assertFalse(text.contains(g.audio));
            m.checks.show();settle();
            AlertDialog phone=ShadowAlertDialog.getLatestAlertDialog();
            page(phone,"Phone diagnostics");
            press(phone,"Check greeting");page(ShadowAlertDialog.getLatestAlertDialog(),"Audio authenticated");
            ShadowAlertDialog.getLatestAlertDialog().dismiss();settle();
            press(phone,"Test greeting playback");
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            page(d,"Play");page(d,"Greeting preview");d.dismiss();
            android.net.Uri uri=android.net.Uri.parse("content://fixture/greeting");
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            Shadows.shadowOf(m.getContentResolver()).registerOutputStream(uri,out);
            m.mail.settings.pending=g.audio;
            m.onActivityResult(95,android.app.Activity.RESULT_OK,new Intent().setData(uri));settle();
            assertEquals(32044,out.size());assertTrue(v.verify(g.audio));
        }
    }
    @Test public void noTrialOrSessionAfterRestart(){
        Context app=RuntimeEnvironment.getApplication();
        Capabilities old=Capabilities.inspect(app);
        old.session=true;old.provider=Providers.Kind.TRIAL;
        Capabilities now=Capabilities.inspect(app);
        assertFalse(now.session);assertNull(now.provider);
        assertFalse(now.report().contains("FULLY_SUPPORTED"));
        assertEquals("",CallProcessing.label(null));
        assertEquals("System voicemail",CallProcessing.describe(1));
        assertEquals("Call screening",CallProcessing.describe(2));
        assertEquals("Hold requested",CallProcessing.describe(3));
        assertEquals("Phone audio processing",CallProcessing.describe(29));
    }
}

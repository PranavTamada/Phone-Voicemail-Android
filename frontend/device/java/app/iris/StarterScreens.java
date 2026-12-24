package app.iris;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import app.iris.Starting.*;
import java.lang.ref.WeakReference;

/** Turns voicemail on without a PC. One step on each screen, and every step is skipped once it is done. */
final class StarterScreens {
    private static WeakReference<StarterScreens> current=new WeakReference<>(null);
    private final Main m;
    private final LinearLayout body;
    private final AlertDialog dialog;
    private final MakerSteps maker=MakerSteps.of(Build.MANUFACTURER,Build.BRAND);
    private Problem problem;
    private String drawn="";

    static void show(Main m){
        if(Voicemail.ready()){m.toast("Voicemail is on");return;}
        StarterScreens open=current.get();
        if(open!=null && open.m==m && open.dialog.isShowing()){open.draw();return;}
        current=new WeakReference<>(new StarterScreens(m));
    }
    /** Back from the phone's settings. The next step may be done by now. */
    static void resume(Main m){
        StarterScreens open=current.get();
        if(open!=null && open.m==m && open.dialog.isShowing()){open.problem=null;open.draw();}
    }
    private StarterScreens(Main m){
        this.m=m;body=m.form();
        dialog=m.sheet().setView(m.scroll(body)).setNegativeButton("Later",null).create();
        dialog.show();
        draw();
    }
    private String page(){
        if(!new DeviceChecks(m).ordinary(true).isEmpty())return "PHONE";
        if(!Phones.asked(m))return "ABOUT";
        Step next=Starting.next(Phones.developer(m),Phones.usb(m),Phones.wifi(m),Phones.paired(m));
        if(next==Step.READY && !Phones.store(m).getBoolean("background",false))return "BACKGROUND";
        return next.name();
    }
    private void draw(){
        if(!dialog.isShowing())return;
        String page=page();
        if(!page.equals(drawn))problem=null;
        drawn=page;
        body.removeAllViews();m.gap(body,14);
        switch(page){
            case "PHONE":
                title("Iris needs phone access first");
                note(m.isDialer()?"Voicemail needs the Phone and Microphone permissions. Tap Allow each time Android asks.":"Only your phone app may answer a call for you.");
                action(m.isDialer()?"Allow phone and audio":"Choose Iris as phone app",()->{
                    if(!m.isDialer())m.setup();
                    else{String[] wanted=VoicemailScreens.permissions(m);if(wanted.length>0)m.requestPermissions(wanted,VoicemailScreens.PERMISSIONS);}
                });
                break;
            case "ABOUT":
                title("Set up voicemail");
                note("This takes about five minutes, once. You need Wi-Fi or another phone's hotspot. It works without internet.");
                note("Android lets only its developer tools answer and record calls. Iris uses them on this phone and sends nothing anywhere. "+
                    "Some banking apps refuse to open while USB debugging is on.");
                note("After a restart of the phone, voicemail is off until you turn it on again. Iris can do that with one tap if it may "+
                    "switch Wireless debugging on by itself. Android calls that permission \"modify secure system settings\". Iris uses it for this one switch.");
                action("Allow one tap",()->{Phones.oneTap(m,true);draw();});
                second("No, I will use the switch myself",()->{Phones.oneTap(m,false);draw();});
                break;
            case "DEVELOPER":
                title("Turn on Developer options");
                note("Open "+maker.build+". Tap it seven times, then come back here.");
                action("Open About phone",()->open(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)));
                break;
            case "USB":
                title("Turn on USB debugging");
                note("Find USB debugging in Developer options and turn it on. Leave it on. No cable is needed.");
                action("Open Developer options",()->open(developer("enable_adb")));
                break;
            case "WIFI":
                title("Connect to Wi-Fi");
                note("Another phone's hotspot works too, even without internet. You can turn Wi-Fi off again when voicemail is on.");
                action("Open Wi-Fi settings",()->open(new Intent(Settings.ACTION_WIFI_SETTINGS)));
                break;
            case "PAIR":
                title("Pair Iris with this phone");
                note("1. Turn on Wireless debugging and tap its name.\n2. Tap Pair device with pairing code. Leave the pop-up open.\n"+
                    "3. Pull down the notifications and type the 6 digits into the Iris one.");
                note("If the phone asks to allow this network, tick Always allow.");
                action("Open Wireless debugging",()->{StarterReceiver.askForCode(m);open(developer("toggle_adb_wireless"));});
                break;
            case "BACKGROUND":
                title("Let Iris run in the background");
                note(maker.background);
                if(!maker.note().isEmpty())note(maker.note());
                boolean free=m.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(m.getPackageName());
                if(!free)second("Allow background activity",()->open(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+m.getPackageName()))));
                second("Open App info",()->open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+m.getPackageName()))));
                action("Done",()->{Phones.store(m).edit().putBoolean("background",true).apply();draw();});
                break;
            default:
                boolean flip=!Phones.wireless(m) && !Phones.canSwitch(m);
                title(Starter.working?"Turning voicemail on…":"Turn on voicemail");
                if(Starter.working)note("This takes up to half a minute. Iris closes and opens again.");
                else if(flip){
                    note("Turn on Wireless debugging, then come back here. Iris turns it off again by itself.");
                    action("Open Wireless debugging",()->open(developer("toggle_adb_wireless")));
                }else{
                    note("Voicemail then stays on until you turn it off or the phone restarts. You can turn Wi-Fi off afterwards.");
                    action("Turn on voicemail",()->{
                        Starter.turnOn(m.getApplicationContext(),result->{problem=result;draw();});
                        draw();
                    });
                }
        }
        if(problem!=null){
            m.gap(body,10);
            TextView said=m.text(problem.text,16,m.danger(),false);said.setSingleLine(false);m.put(body,said,-2);
            said.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        m.gap(body,10);
    }
    private void title(String value){
        TextView t=m.text(value,23,m.INK,true);t.setSingleLine(false);t.setAccessibilityHeading(true);m.put(body,t,-2);
    }
    private void note(String value){m.gap(body,9);m.wrap(body,value,16,m.SUB);}
    private TextView second(String label,Runnable run){
        TextView b=m.button(label,run);b.setSingleLine(false);b.setMinimumHeight(m.dp(52));m.gap(body,10);m.put(body,b,-2);return b;
    }
    private void action(String label,Runnable run){m.styleButton(second(label,run),m.ui.hue,true);}
    /** Android scrolls to the row with this name where it can. Otherwise the list opens at the top. */
    private static Intent developer(String row){
        Bundle at=new Bundle();at.putString(":settings:fragment_args_key",row);
        return new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(":settings:fragment_args_key",row).putExtra(":settings:show_fragment_args",at);
    }
    private void open(Intent page){
        try{m.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));}
        catch(RuntimeException missing){m.toast("Open the phone's Settings for this step");}
    }
}

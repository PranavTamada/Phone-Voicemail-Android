package app.iris;

import java.net.InetAddress;
import java.util.Collection;

/** What the built-in starter may do and what it says. No Android types, so every rule is tested on the PC. */
final class Starting {
    /** Iris only ever talks to its own phone. */
    static final String HOST="127.0.0.1";
    enum Problem {
        NO_WIFI("Connect to Wi-Fi first. Another phone's hotspot works too, even without internet."),
        DEVELOPER_OFF("Developer options are off. Turn them on first."),
        USB_OFF("USB debugging is off. Turn it on in Developer options and leave it on. Voicemail stops without it."),
        WIRELESS_OFF("Wireless debugging is off. Turn it on, then come back to Iris."),
        NOT_ALLOWED("The phone did not turn on Wireless debugging. If it asks, allow it on this network and tick Always allow."),
        WRONG_CODE("That code did not work. Close the pop-up, tap Pair device with pairing code again and type the new code."),
        NO_POPUP("Iris cannot see the pairing pop-up. Leave it open on the screen while you type the code here."),
        PAIRING_LOST("The phone no longer knows Iris. Pair once more. It takes about a minute."),
        NOT_FOUND("Iris could not reach Wireless debugging on this phone. Turn it off and on again, then try once more."),
        BUSY("Finish the call first."),
        REFUSED("The phone refused to start voicemail. Try again. If it keeps happening, use the PC method."),
        KEY("Iris could not read its pairing key. Restart Iris and pair again.");
        final String text;
        Problem(String text){this.text=text;}
    }
    static final class Stopped extends Exception {
        final Problem problem;
        Stopped(Problem problem){super(problem.name());this.problem=problem;}
    }
    /** Six digits, however they were typed. Null when it cannot be a pairing code. */
    static String code(CharSequence typed){
        if(typed==null)return null;
        String digits=typed.toString().replaceAll("[\\s-]","");
        return digits.matches("[0-9]{6}")?digits:null;
    }
    /** The network also announces other phones. Only an address of this phone counts. */
    static boolean mine(InetAddress found,Collection<InetAddress> own){
        return found!=null && !found.isAnyLocalAddress() && !found.isMulticastAddress() &&
            (found.isLoopbackAddress() || own.contains(found));
    }
    /** Nobody listens there. The library hides this inside other exceptions. */
    static boolean closed(Throwable failure){
        for(int depth=0;failure!=null && depth<8;depth++,failure=failure.getCause())
            if(failure instanceof java.net.ConnectException)return true;
        return false;
    }
    static boolean port(int port){return port>=1024 && port<=65535;}
    static boolean host(String host){return HOST.equals(host);}

    /** The four steps in order. The screens show the first one that is not done. */
    enum Step {DEVELOPER,USB,WIFI,PAIR,READY}
    static Step next(boolean developer,boolean usb,boolean wifi,boolean paired){
        return !developer?Step.DEVELOPER:!usb?Step.USB:!wifi?Step.WIFI:!paired?Step.PAIR:Step.READY;
    }

    static final String DONE="IRIS-STARTED",FAILED="IRIS-FAILED";
    private static final String FILE="/data/local/tmp/iris-watch.sh";
    /**
     * The only command Iris can send. It copies the watcher out of the installed app and starts it. Nothing in it
     * comes from the owner, the network or a file. The two values are checked here and again by the watcher.
     */
    private static final String CLOSE="settings put global adb_wifi_enabled 0";
    static String command(String code,String token,boolean oneTap){
        if(!code.matches("[0-9]{6}") || !ResumeToken.wellFormed(token))throw new IllegalArgumentException();
        return "f="+FILE+"; a=$(pm path app.iris.device | sed -n 's/^package://p' | head -n 1); "+
            "unzip -p \"$a\" assets/iris-watch.sh > $f.new && tail -n 1 $f.new | grep -q '^# end$' && mv -f $f.new $f || { echo "+FAILED+"; "+CLOSE+"; exit 1; }; "+
            (oneTap?"pm grant app.iris.device android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1; ":"")+
            "if sh $f start "+code+" "+token+" phone </dev/null >/dev/null 2>&1; then echo "+DONE+"; else echo "+FAILED+"; "+CLOSE+"; fi";
    }
}

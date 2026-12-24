package app.iris;

import android.content.*;
import android.net.*;
import android.net.nsd.*;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** What the starter needs to know about this phone: its switches, its Wi-Fi and its own debugging port. */
final class Phones {
    static final String PAIRING="_adb-tls-pairing._tcp",CONNECT="_adb-tls-connect._tcp";
    private static final String WIRELESS="adb_wifi_enabled";
    static SharedPreferences store(Context c){return c.getSharedPreferences("iris-starter",Context.MODE_PRIVATE);}
    static boolean paired(Context c){return store(c).getBoolean("paired",false) && AdbKey.file(c).exists();}
    static void paired(Context c,boolean value){store(c).edit().putBoolean("paired",value).commit();}
    /** The owner's answer to "may Iris switch Wireless debugging on by itself". */
    static boolean oneTap(Context c){return store(c).getBoolean("oneTap",false);}
    static void oneTap(Context c,boolean value){store(c).edit().putBoolean("oneTap",value).putBoolean("asked",true).commit();}
    static boolean asked(Context c){return store(c).getBoolean("asked",false);}

    private static boolean on(Context c,String name){return Settings.Global.getInt(c.getContentResolver(),name,0)==1;}
    static boolean developer(Context c){return on(c,Settings.Global.DEVELOPMENT_SETTINGS_ENABLED);}
    static boolean usb(Context c){return on(c,Settings.Global.ADB_ENABLED);}
    static boolean wireless(Context c){return on(c,WIRELESS);}
    static boolean canSwitch(Context c){
        return oneTap(c) && c.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    /** The one setting Iris may change, and only after the owner agreed. */
    static boolean wireless(Context c,boolean value){
        if(!canSwitch(c))return false;
        try{return Settings.Global.putInt(c.getContentResolver(),WIRELESS,value?1:0);}
        catch(RuntimeException refused){return false;}
    }
    static boolean wifi(Context c){
        ConnectivityManager networks=c.getSystemService(ConnectivityManager.class);
        for(Network network:networks.getAllNetworks()){
            NetworkCapabilities is=networks.getNetworkCapabilities(network);
            if(is!=null && is.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !is.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return true;
        }
        return false;
    }
    static Collection<InetAddress> own(){
        Set<InetAddress> all=new HashSet<>();
        try{
            for(NetworkInterface each:Collections.list(NetworkInterface.getNetworkInterfaces()))all.addAll(Collections.list(each.getInetAddresses()));
        }catch(SocketException unavailable){/* Then nothing is ours and nothing is contacted. */}
        return all;
    }
    /**
     * Listens for this phone's own debugging ports. Other phones are ignored. Android remembers ports that closed a
     * moment ago, so there may be several and only the caller learns which one is alive.
     */
    static final class Ports implements NsdManager.DiscoveryListener,AutoCloseable {
        private final NsdManager nsd;
        private final Handler main=new Handler(Looper.getMainLooper());
        private final BlockingQueue<Integer> found=new LinkedBlockingQueue<>();
        private final Set<Integer> seen=Collections.synchronizedSet(new HashSet<>());
        private final List<NsdManager.ServiceInfoCallback> watching=Collections.synchronizedList(new ArrayList<>());
        private final long end;
        Ports(Context c,String type,long limit){
            nsd=c.getSystemService(NsdManager.class);end=android.os.SystemClock.elapsedRealtime()+limit;
            nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,this);
        }
        /** The next port that was not tried yet, or 0 when the time is over. */
        int next()throws InterruptedException{
            Integer port=found.poll(Math.max(0,end-android.os.SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS);
            return port==null?0:port;
        }
        void update(NsdServiceInfo info){
            for(InetAddress address:info.getHostAddresses())
                if(Starting.mine(address,own()) && Starting.port(info.getPort())){
                    if(seen.add(info.getPort()))found.add(info.getPort());
                    return;
                }
        }
        public void onServiceFound(NsdServiceInfo service){
            NsdManager.ServiceInfoCallback each=new NsdManager.ServiceInfoCallback(){
                public void onServiceUpdated(NsdServiceInfo info){update(info);}
                public void onServiceLost(){}
                public void onServiceInfoCallbackRegistrationFailed(int error){watching.remove(this);}
                public void onServiceInfoCallbackUnregistered(){}
            };
            watching.add(each);
            try{nsd.registerServiceInfoCallback(service,main::post,each);}catch(RuntimeException busy){watching.remove(each);}
        }
        public void onServiceLost(NsdServiceInfo service){}
        public void onDiscoveryStarted(String type){}
        public void onDiscoveryStopped(String type){}
        public void onStartDiscoveryFailed(String type,int error){}
        public void onStopDiscoveryFailed(String type,int error){}
        @Override public void close(){
            try{nsd.stopServiceDiscovery(this);}catch(RuntimeException never){/* It had not started. */}
            for(NsdManager.ServiceInfoCallback each:new ArrayList<>(watching))
                try{nsd.unregisterServiceInfoCallback(each);}catch(RuntimeException gone){/* Already removed. */}
        }
    }
}

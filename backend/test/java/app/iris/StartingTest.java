package app.iris;

import app.iris.Starting.*;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** The rules of the built-in starter: which address, which command, which step and which words. */
public final class StartingTest {
    static int count;
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);count++;}
    static final String TOKEN="0123456789abcdef0123456789abcdef";
    static boolean refuses(String code,String token){
        try{Starting.command(code,token,true);return false;}catch(IllegalArgumentException expected){return true;}
    }
    public static void main(String[] args)throws Exception{
        check("123456".equals(Starting.code(" 123 456 ")) && "123456".equals(Starting.code("123-456")),"spaces and dashes are fine");
        for(String bad:new String[]{null,"","12345","1234567","12a456","１２３４５６"})check(Starting.code(bad)==null,"not a code: "+bad);

        for(String other:new String[]{null,"","localhost","0.0.0.0","127.0.0.2","192.168.1.20","10.0.2.2","::1","example.com","127.0.0.1 ","127.0.0.1.example.com"})
            check(!Starting.host(other),"only this phone: "+other);
        check(Starting.host("127.0.0.1"),"this phone");
        InetAddress mine=InetAddress.getByAddress(new byte[]{(byte)192,(byte)168,1,20}),neighbour=InetAddress.getByAddress(new byte[]{(byte)192,(byte)168,1,21});
        List<InetAddress> own=Collections.singletonList(mine);
        check(Starting.mine(mine,own) && Starting.mine(InetAddress.getLoopbackAddress(),own),"my own port");
        check(!Starting.mine(neighbour,own) && !Starting.mine(null,own) && !Starting.mine(mine,Collections.emptyList()),"the port of another phone is ignored");
        check(!Starting.mine(InetAddress.getByAddress(new byte[4]),own) && !Starting.mine(InetAddress.getByAddress(new byte[]{(byte)224,0,0,(byte)251}),own),"no wildcard and no multicast");
        check(!Starting.port(0) && !Starting.port(-1) && !Starting.port(80) && !Starting.port(65536) && Starting.port(45309),"a real port");

        java.net.ConnectException refused=new java.net.ConnectException();
        check(Starting.closed(refused) && Starting.closed(new java.io.IOException(refused)) && Starting.closed(new RuntimeException(new java.io.IOException(refused))),"an old port is not a lost pairing");
        check(!Starting.closed(null) && !Starting.closed(new java.io.IOException("Connection failed")) && !Starting.closed(new java.net.SocketTimeoutException()),"a phone that hangs up is not an old port");

        check(Starting.next(false,false,false,false)==Step.DEVELOPER && Starting.next(true,false,false,false)==Step.USB &&
            Starting.next(true,true,false,true)==Step.WIFI && Starting.next(true,true,true,false)==Step.PAIR &&
            Starting.next(true,true,true,true)==Step.READY,"one missing step at a time");

        String plain=Starting.command("123456",TOKEN,false),oneTap=Starting.command("123456",TOKEN,true);
        check(!plain.contains("pm grant") && oneTap.contains("pm grant app.iris.device android.permission.WRITE_SECURE_SETTINGS "),"the permission only with the owner's yes");
        check(oneTap.split("pm grant",-1).length==2 && !oneTap.contains("appops") && !oneTap.contains("install") && !oneTap.contains("tcpip"),"one permission and nothing else");
        check(plain.contains("start 123456 "+TOKEN+" phone "),"starts the watcher");
        String other="ffffffffffffffffffffffffffffffff";
        check(plain.replace(TOKEN,"T").replace("123456","C").equals(Starting.command("777777",other,false).replace(other,"T").replace("777777","C")),"a fixed command");
        for(String bad:new String[]{"12345","1234567","12345;","$(id) ","123456\n"})check(refuses(bad,TOKEN),"code "+bad);
        for(String bad:new String[]{"",TOKEN+"0",TOKEN.substring(1)+";",TOKEN.substring(1)+" ","`reboot`"})check(refuses("123456",bad),"token "+bad);
        // It says "started" only after the start script has come back, and closes the port when that fails.
        check(plain.matches("(?s).*; if sh \\$f start [0-9]{6} [0-9a-f]{32} phone [^;]*; then echo IRIS-STARTED; else echo IRIS-FAILED; settings put global adb_wifi_enabled 0; fi"),"success is proven");

        byte[] script=Files.readAllBytes(Paths.get("iris-watch.sh"));
        String text=new String(script,StandardCharsets.UTF_8);
        check(!text.contains("\r") && text.endsWith("# end\n") && plain.contains("'^# end$'"),"a half copied watcher is never started");

        for(Problem p:Problem.values()){
            check(p.text.endsWith(".") && p.text.length()<140,"short: "+p);
            for(String word:new String[]{"adb","TLS","port","null","Exception"})check(!p.text.contains(word),"plain words: "+p);
        }
        Set<String> texts=new HashSet<>();
        for(Problem p:Problem.values())check(texts.add(p.text),"its own message: "+p);

        for(String[] phone:new String[][]{{"realme","realme","realme"},{"OPPO","OPPO","Oppo"},{"OnePlus","OnePlus","OnePlus"},{"Xiaomi","Redmi","Xiaomi"},{"vivo","iQOO","Vivo"},{"samsung","samsung","Samsung"}}){
            MakerSteps steps=MakerSteps.of(phone[0],phone[1]);
            check(steps.maker.equals(phone[2]) && !steps.build.isEmpty() && !steps.background.isEmpty(),"steps for "+phone[2]);
            check(steps.confirmed || steps.note().contains("not confirmed"),"says what is not confirmed: "+phone[2]);
        }
        check(MakerSteps.of(null,null).maker.isEmpty() && !MakerSteps.of("Google","google").note().isEmpty(),"any other phone");
        System.out.println("PASS  "+count+" built-in starter checks");
    }
}

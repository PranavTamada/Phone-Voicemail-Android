package app.iris.core.audio.trial;

import org.junit.Test;
import java.util.zip.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

/** Source and endpoint constraints from the developer suite. No hardware is opened. */
public class LabChecks {
  @Test public void packageIsolation()throws Exception{
      for(boolean device:new boolean[]{false,true}){
          try(ZipFile apk=new ZipFile(device?"build/Iris-Device.apk":"build/Iris.apk")){
              StringBuilder code=new StringBuilder();
              for(ZipEntry entry:Collections.list(apk.entries())){
                  String name=entry.getName();
                  assertFalse(name,name.matches("(?i).*[.](pcm|wav|mp3|m4a|jks|py|zip)"));
                  if(name.endsWith(".dex"))code.append(new String(apk.getInputStream(entry).readAllBytes(),StandardCharsets.ISO_8859_1));
              }
              String dex=code.toString();
              assertTrue(dex.contains("Lapp/iris/Calls;"));
              for(String forbidden:new String[]{"Confirm and record reply","Confirm greeting only",
                  "See device for details","grantRuntimePermission","executeShellCommand",
                  "android.permission.WRITE_SETTINGS","adb_allowed_connection_time",
                  "Landroid/accessibilityservice/AccessibilityService;","Landroid/provider/Settings$Secure;"})
                  assertFalse(forbidden,dex.contains(forbidden));
              // The built-in starter. The ordinary app must not even contain the words.
              for(String starter:new String[]{"android.permission.WRITE_SECURE_SETTINGS","adb_wifi_enabled","adb_enabled",
                  "development_settings_enabled","_adb-tls-pairing","android.settings.APPLICATION_DEVELOPMENT_SETTINGS",
                  "Lapp/iris/LocalAdb;","Lio/github/muntashirakon/adb/AdbConnection;","Lorg/conscrypt/Conscrypt;"})
                  assertEquals(starter,device,dex.contains(starter));
              // The library would write the phone's debugging identity to the log.
              for(String logged:new String[]{"Handshake succeeded","Failed to encrypt peer info"})assertFalse(logged,dex.contains(logged));
              for(String symbol:new String[]{"Lapp/iris/UsbTrial;","Lapp/iris/TestPanel;","Lapp/iris/SessionPermit;","Lapp/iris/CallPermit;",
                      "Landroid/app/UiAutomation;","Lapp/iris/TrialStatus;","Lapp/iris/TrialReport;","adoptShellPermissionIdentity","dropShellPermissionIdentity","getUiAutomation"})
                  assertEquals(symbol,device,dex.contains(symbol));
              for(String type:new String[]{"AndroidTrial","Trial","Handset","Downlink","Runner","Capture"})
                  assertEquals(type,device,dex.contains("Lapp/iris/core/audio/trial/"+type+";"));
              for(String name:new String[]{"Rehearsal;","SilentPort;","DemoCall;","Simulation;","Skip ahead","app.iris.SIMULATE","Simulated SIM","Simulate call"})
                  assertFalse(name,dex.contains(name));
          }
      }
  }
  @Test public void instrumentationRegistration()throws Exception{
      for(boolean device:new boolean[]{false,true}){
          String xml=java.nio.file.Files.readString(java.nio.file.Path.of(device?
              "build/device-manifest.xml":"frontend/AndroidManifest.xml"));
          assertEquals(device,xml.contains("android:name=\"app.iris.TrialStatus\" android:exported=\"true\" android:permission=\"android.permission.DUMP\""));
          assertFalse(xml.contains("<uses-permission android:name=\"android.permission.DUMP\""));
          for(String access:new String[]{"WRITE_SETTINGS","QUERY_ALL_PACKAGES",
              "BIND_ACCESSIBILITY_SERVICE","REQUEST_INSTALL_PACKAGES","SYSTEM_ALERT_WINDOW"})
              assertFalse(access,xml.contains("android.permission."+access));
          // The built-in starter needs these. The ordinary app stays without a network.
          for(String access:new String[]{"INTERNET","ACCESS_NETWORK_STATE","WRITE_SECURE_SETTINGS","RECEIVE_BOOT_COMPLETED","REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"})
              assertEquals(access,device,xml.contains("<uses-permission android:name=\"android.permission."+access+"\""));
          assertEquals(device,xml.contains("android:name=\"app.iris.StarterReceiver\" android:exported=\"false\""));
          assertTrue(xml.contains("android:allowBackup=\"false\""));
          assertEquals(device?1:0,xml.split("<instrumentation",-1).length-1);
          assertEquals(device,xml.contains("android:name=\"app.iris.UsbTrial\" android:targetPackage=\"app.iris.device\""));
      }
  }
  @Test public void redactPlatformFailures(){
      assertFalse(AndroidTrial.problem(new SecurityException("fixture")).contains("fixture"));
      assertFalse(AndroidTrial.problem(new java.io.IOException("fixture")).contains("fixture"));
      assertFalse(AndroidTrial.problem(new RuntimeException("fixture")).contains("fixture"));
      assertTrue(AndroidTrial.problem(new Trial.Stop("rxWrongSource")).contains("rxWrongSource"));
  }
  @Test public void routeMapping(){
     assertTrue(AndroidTrial.matches(2,7));assertTrue(AndroidTrial.matches(2,26));assertTrue(AndroidTrial.matches(2,23));
     assertTrue(AndroidTrial.matches(3,3));assertTrue(AndroidTrial.matches(3,22));assertTrue(AndroidTrial.matches(1,1));
     assertFalse(AndroidTrial.matches(1,2));assertFalse(AndroidTrial.matches(4,2));assertFalse(AndroidTrial.matches(5,7));
     assertFalse(AndroidTrial.matches(2,8));assertFalse(AndroidTrial.matches(2,1));assertFalse(AndroidTrial.matches(-1,-1));
  }
  @Test public void rxMustBeUnmutedCallDownlink()throws Exception{
      Downlink.check(18,true,3,3,false);
      for(int i=0;i<5;i++){
          try{Downlink.check(i==0?15:18,i!=1,i==2?1:3,i==3?4:3,i==4);fail("wrong input accepted");}catch(Trial.Stop required){}
      }
      assertFalse(AndroidTrial.matches(3,11));
  }
}

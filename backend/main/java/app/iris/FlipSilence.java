package app.iris;

import android.content.Context;
import android.hardware.*;
import android.telecom.TelecomManager;

/** Silences a ringing call when the phone is turned over onto its face. */
final class FlipSilence implements SensorEventListener {
    // Gravity along the screen is about +9.8 face up and -9.8 face down.
    private static final float FACING=7;
    private final Context context;
    private final Runnable silenced;
    private SensorManager sensors;
    private boolean wasUp;
    FlipSilence(Context context,Runnable silenced){
        this.context=context;
        this.silenced=silenced;
    }
    void start(){
        if(sensors!=null || !context.getSharedPreferences("iris",0).getBoolean("flipSilence",false))return;
        SensorManager manager=context.getSystemService(SensorManager.class);
        Sensor tilt=manager==null?null:manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if(tilt==null)return;
        wasUp=false;
        sensors=manager;
        sensors.registerListener(this,tilt,SensorManager.SENSOR_DELAY_UI);
    }
    void stop(){
        if(sensors!=null)sensors.unregisterListener(this);
        sensors=null;
    }
    /** Only a turn counts. A phone that was already lying face down keeps ringing. */
    void tilt(float z){
        if(z>FACING)wasUp=true;
        else if(z<-FACING && wasUp){
            wasUp=false;
            try{context.getSystemService(TelecomManager.class).silenceRinger();}
            catch(SecurityException notDefault){return;}
            silenced.run();
        }
    }
    @Override public void onSensorChanged(SensorEvent event){tilt(event.values[2]);}
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
}

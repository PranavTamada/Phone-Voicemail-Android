package app.iris;

import android.content.Context;
import android.media.*;
import android.provider.Settings;

/** The keypad beep, when the phone's own "dial pad tones" setting is on. */
final class KeypadTone {
    private static ToneGenerator tones;
    static boolean wanted(Context context){
        return Settings.System.getInt(context.getContentResolver(),Settings.System.DTMF_TONE_WHEN_DIALING,0)==1
            && context.getSystemService(AudioManager.class).getRingerMode()==AudioManager.RINGER_MODE_NORMAL;
    }
    static void play(Context context,char digit){
        int tone=digit=='*'?ToneGenerator.TONE_DTMF_S:digit=='#'?ToneGenerator.TONE_DTMF_P:
            digit>='0' && digit<='9'?ToneGenerator.TONE_DTMF_0+digit-'0':-1;
        if(tone<0 || !wanted(context))return;
        try{
            if(tones==null)tones=new ToneGenerator(AudioManager.STREAM_DTMF,70);
            tones.startTone(tone,120);
        }catch(RuntimeException unavailable){tones=null;}
    }
}

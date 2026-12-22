package app.iris;

import android.os.Build;
import android.telecom.Call;

/** Reporting only. Platform processing never signals an Iris session or permission. */
final class CallProcessing {
    static String label(Call call){
        if(call==null || Build.VERSION.SDK_INT<30 || call.getState()!=Call.STATE_AUDIO_PROCESSING)return "";
        if(Build.VERSION.SDK_INT>=37)try{return Api37.read(call);}
        catch(RuntimeException changed){return "Processing unavailable";}
        return "Phone audio processing";
    }
    @android.annotation.TargetApi(37)
    private static class Api37 {
        static String read(Call call){
            return describe(call.getAudioProcessingUseCase());
        }
    }
    static String describe(int value){
        switch(value){
            case Call.AUDIO_PROCESSING_USE_CASE_VOICEMAIL:return "System voicemail";
            case Call.AUDIO_PROCESSING_USE_CASE_CALL_SCREENING:return "Call screening";
            case Call.AUDIO_PROCESSING_USE_CASE_ASK_TO_HOLD:return "Hold requested";
            default:return "Phone audio processing";
        }
    }
}

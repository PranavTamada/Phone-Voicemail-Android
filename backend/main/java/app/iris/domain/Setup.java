package app.iris.domain;

/** Stable saved page numbers from 0.30. Iris Device skips pages 3 and 4. See PhoneSetup. */
public final class Setup {
    public static final int DONE=7;
    public static int resume(int saved){
        if(saved<0 || saved>=DONE)return DONE;
        return saved==5?4:saved; // Preferences now open within the greeting step.
    }
    public static int next(int step){return resume(step)==4?6:Math.min(step+1,DONE);}
    public static int back(int step){return step==6?4:Math.max(step-1,0);}
    public static int number(int step){return step==6?6:step+1;}

    /** Only this small set of stages is stored for local checks. Never store platform text. */
    public enum Failure {
        NONE("No local failure recorded"),
        CHECK("Compatibility · Android or storage check unavailable. Unlock Iris and retry."),
        GREETING("Greeting · No usable default. Open Greetings to select or repair it."),
        PLAYBACK("Playback · Check the selected media output, audio focus and recording."),
        AUTHORIZATION("Authorization · Android has no supported standalone SIM audio provider.");
        public final String description;
        Failure(String value){description=value;}
        public static Failure restore(String stored){
            for(Failure value:values())if(value.name().equals(stored))return value;
            return NONE;
        }
    }
    private Setup(){}
}

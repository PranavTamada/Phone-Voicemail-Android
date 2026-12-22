package app.iris.domain;

/** The owner's choices for answering an unanswered call. Off unless the owner turns it on. */
public final class AutoAnswer {
    public static final int[] DELAYS={10,15,20,25};
    public static final int DEFAULT_DELAY=20;
    private AutoAnswer(){}
    /** Seconds of ringing before Iris answers. Anything unknown falls back to the default. */
    public static int delay(int stored){
        for(int value:DELAYS)if(value==stored)return value;
        return DEFAULT_DELAY;
    }
}

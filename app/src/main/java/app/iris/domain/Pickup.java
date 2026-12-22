package app.iris.domain;

/** Only an explicit, current confirmation can claim an incoming call. */
public final class Pickup {
    private Pickup(){}
    public static boolean canClaim(Session.Access access,boolean replies,boolean sameCall,
                                   boolean sameAccount,boolean sameEndpoint,boolean confirmed){
        return sameCall && sameAccount && sameEndpoint && confirmed && access.ringing && access.available(replies);
    }
}

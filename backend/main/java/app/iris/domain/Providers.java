package app.iris.domain;

/** The caller supplies only adapters actually linked into this build. Never persist a choice. */
public final class Providers {
    public enum Kind { NATIVE, PUBLIC, TRIAL }
    public enum Level { FULLY_SUPPORTED, NATIVE_INTEGRATION_AVAILABLE, PARTIALLY_SUPPORTED,
        REQUIRES_CONFIGURATION, DEVELOPER_TEST_ONLY, REQUIRES_PHYSICAL_VALIDATION, UNSUPPORTED }

    /** This check can only reject or nominate an adapter. It cannot grant an audio scope. */
    public interface Provider {
        Kind kind();
        /** Empty only if the current call and requested operation pass the provider's checks. */
        String check(boolean reply,boolean prepare);
    }
    public static final class Choice {
        public final Provider provider;
        public final String reason;
        private Choice(Provider p,String r){provider=p;reason=r;}
    }
    public static Choice choose(boolean reply,boolean allowTrial,boolean prepare,Provider... installed){
        String failure=null;
        for(Kind kind:Kind.values()){
            if(kind==Kind.TRIAL && !allowTrial)continue;
            for(Provider p:installed){
                if(p.kind()!=kind)continue;
                String issue=p.check(reply,prepare);
                if(issue!=null && issue.isEmpty())return new Choice(p,"");
                if(failure==null)failure=issue;
            }
        }
        return new Choice(null,failure!=null?failure:restriction(reply));
    }
    public static String restriction(boolean reply){
        return "Android requires system access to send a greeting into a SIM call"+
            (reply?" and record only the caller.":".")+" The phone app role cannot grant this access.";
    }
    /** Capability display only. A trial can never imply consumer readiness, even after a call. */
    public static Level level(boolean voice,boolean configured,Kind available,boolean live,boolean verified){
        if(!voice)return Level.UNSUPPORTED;
        if(!configured)return Level.REQUIRES_CONFIGURATION;
        if(available==Kind.TRIAL)return live?Level.REQUIRES_PHYSICAL_VALIDATION:Level.DEVELOPER_TEST_ONLY;
        if(available==null || !live)return Level.PARTIALLY_SUPPORTED;
        if(!verified)return Level.REQUIRES_PHYSICAL_VALIDATION;
        return available==Kind.NATIVE?Level.NATIVE_INTEGRATION_AVAILABLE:Level.FULLY_SUPPORTED;
    }
    private Providers(){}
}

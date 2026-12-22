package app.iris.tests;

import app.iris.domain.Providers;
import app.iris.domain.Setup;
import static app.iris.domain.Providers.Kind.*;
import static app.iris.domain.Providers.Level.*;

public final class ProviderTest {
    private static final class Candidate implements Providers.Provider {
        final Providers.Kind kind;
        boolean tx,rx;
        Candidate(Providers.Kind k,boolean tx,boolean rx){kind=k;this.tx=tx;this.rx=rx;}
        public Providers.Kind kind(){return kind;}
        public String check(boolean reply,boolean prepare){return !tx?"no greeting":reply && !rx?"no reply":"";}
    }
    public static void main(String[] args){
        Candidate nativeApp=new Candidate(NATIVE,true,true);
        Candidate platform=new Candidate(PUBLIC,true,true);
        Candidate trial=new Candidate(TRIAL,true,true);
        assert Providers.choose(true,false,false).provider==null;
        assert Providers.choose(true,false,false,trial).provider==null;
        assert Providers.choose(true,true,true,trial,platform,nativeApp).provider==nativeApp;
        nativeApp.rx=false;
        assert Providers.choose(true,true,true,trial,platform,nativeApp).provider==platform;
        assert Providers.choose(false,false,true,nativeApp).provider==nativeApp;
        platform.tx=false;
        assert Providers.choose(true,true,true,trial,platform,nativeApp).provider==trial;
        trial.rx=false;
        assert Providers.choose(true,true,true,trial).reason.equals("no reply");
        trial.tx=false;
        assert Providers.choose(false,true,false,trial).provider==null;
        assert Providers.level(false,true,null,false,false)==UNSUPPORTED;
        assert Providers.level(true,false,null,false,false)==REQUIRES_CONFIGURATION;
        assert Providers.level(true,true,null,false,false)==PARTIALLY_SUPPORTED;
        assert Providers.level(true,true,TRIAL,false,false)==DEVELOPER_TEST_ONLY;
        assert Providers.level(true,true,TRIAL,true,true)==REQUIRES_PHYSICAL_VALIDATION;
        assert Providers.level(true,true,NATIVE,true,true)==NATIVE_INTEGRATION_AVAILABLE;
        assert Providers.level(true,true,PUBLIC,true,true)==FULLY_SUPPORTED;
        assert Providers.level(true,true,PUBLIC,true,false)==REQUIRES_PHYSICAL_VALIDATION;
        assert Providers.level(true,true,PUBLIC,false,true)==PARTIALLY_SUPPORTED;
        assert Providers.level(true,true,null,false,true)==PARTIALLY_SUPPORTED;
        // Retain 0.30 progress. The unsupported pairing step must never be offered.
        assert Setup.resume(0)==0 && Setup.resume(3)==3;
        assert Setup.resume(4)==4 && Setup.resume(5)==4 && Setup.resume(6)==6;
        assert Setup.resume(7)==7 && Setup.resume(1234)==7;
        assert Setup.next(4)==6 && Setup.back(6)==4 && Setup.next(6)==7;
        assert Setup.Failure.restore("PLAYBACK")==Setup.Failure.PLAYBACK;
        assert Setup.Failure.restore("untrusted 123456")==Setup.Failure.NONE;
        assert Setup.Failure.restore(null)==Setup.Failure.NONE;
        System.out.println("PASS  phone-only setup continuity, optional step and private failure vocabulary");
        System.out.println("PASS  provider order, missing scopes, restart, eligibility and seven compatibility levels");
    }
}

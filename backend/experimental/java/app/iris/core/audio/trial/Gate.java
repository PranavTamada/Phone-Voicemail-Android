package app.iris.core.audio.trial;

/** Transitions are serialized with worker checks. Sticky barriers belong to one observed call only. */
final class Gate {
    final Object owner;
    final boolean incoming;
    String barrier;
    long revision;
    boolean active, priorActive, muted, stable, available, checking, used;
    String route="",account="", path="";
    Gate(Object call,boolean ring){
        owner=call;incoming=ring;
        if(call==null||!ring)block("Not a fresh incoming call");
    }
    synchronized void block(String reason){
        if(barrier==null){barrier=reason;change();}
    }
    synchronized void change(){revision++;stable=false;}
    synchronized void update(boolean isActive,boolean micOff,String device,String physical,String sim,boolean supported){
        if(sim==null||sim.isEmpty()||device==null||device.isEmpty()||physical==null||physical.isEmpty()){
            block("Identity or route missing");return;
        }
        if(priorActive&&!isActive)block("Call no longer active");
        if(!account.isEmpty()&&!account.equals(sim))block("Account changed");
        if(active!=isActive||muted!=micOff||!device.equals(route)||!physical.equals(path)||available!=supported){
            change();
            if(checking)block("Call, mute or audio path changed");
        }
        priorActive|=isActive;active=isActive;muted=micOff;
        route=device;path=physical;account=sim;available=supported;
    }
    synchronized boolean stabilize(long expected){
        if(expected!=revision || barrier!=null || checking || used || !active || !available || !muted)return false;
        stable=true;return true;
    }
    synchronized String reason(){
        if(barrier!=null)return barrier;
        if(!active)return "Answer the test call first";
        if(checking)return "Greeting in progress";
        if(!available)return "Require verified SIM, In call mode and a supported local endpoint";
        if(!muted)return "Mute your microphone and wait for confirmation";
        if(!stable)return "Checking the route";
        if(used)return "Attempt finished";
        return "";
    }
    synchronized boolean begin(Object call,long expected){
        if(call!=owner||expected!=revision||!reason().isEmpty())return false;
        checking=used=true;
        return true;
    }
    synchronized void finish(){checking=false;}
}

package app.iris;

import android.os.*;
import android.telecom.*;
import java.util.*;
import static android.telecom.CallAudioState.*;

/** Telecom owns call routing. Never redirect music or guess that a request succeeded. */
final class CallOutputs {
    static final class Option {
        final String id,label;
        final int route;
        final Object endpoint;
        Option(int route,String id,String label,Object endpoint){
            this.route=route;this.id=id;this.label=label;this.endpoint=endpoint;
        }
        String icon(){
            switch(route){
                case ROUTE_BLUETOOTH:return "Bluetooth";
                case ROUTE_WIRED_HEADSET:return "Headset";
                case ROUTE_EARPIECE:return "Phone";
                default:return "Speaker";
            }
        }
    }
    static Option legacy(int route){
        String label=route==ROUTE_BLUETOOTH?"Bluetooth":route==ROUTE_WIRED_HEADSET?"Wired headset":
            route==ROUTE_SPEAKER?"Speaker":"Earpiece";
        return new Option(route,"route:"+route,label,null);
    }
    final Calls service;
    final Handler main=new Handler(Looper.getMainLooper());
    final List<Option> options=new ArrayList<>();
    Option active,pending;
    boolean modern,muted;
    CallAudioState lastAudio;
    int ticket;
    final Runnable timeout=()->fail(ticket);
    CallOutputs(Calls service){this.service=service;}
    void audio(CallAudioState state){
        if(state==null)return;
        lastAudio=state;muted=state.isMuted();
        if(!modern){
            options.clear();active=null;
            for(int route:new int[]{ROUTE_EARPIECE,ROUTE_WIRED_HEADSET,ROUTE_SPEAKER,ROUTE_BLUETOOTH}){
                if((state.getSupportedRouteMask()&route)==0)continue;
                Option item=legacy(route);options.add(item);
                if(route==state.getRoute())active=item;
            }
        }
        changed();
    }
    void setMuted(boolean value){muted=value;changed();}
    Option find(String id){
        for(Option item:options)if(item.id.equals(id))return item;
        return null;
    }
    boolean selected(Option item){return active!=null&&item.id.equals(active.id);}
    void changed(){
        if(pending!=null){
            if(selected(pending))clear();
            else if(find(pending.id)==null){fail(ticket);return;}
        }
        if(Calls.service==service){
            Faults.guard("voicemail",service.mail::changed);
            Faults.guard("proximity",service.proximity::update);
            if(Calls.screen!=null)Faults.guard("call screen",()->Calls.screen.audioChanged());
        }
    }
    void clear(){main.removeCallbacks(timeout);pending=null;ticket++;}
    void fail(int request){
        if(ticket!=request||pending==null)return;
        String name=pending.label;
        clear();changed();
        if(Calls.service==service&&Calls.screen!=null)Calls.screen.toast("Couldn’t switch to "+name+". Check the connection and try again.");
    }
    void choose(String id){
        Option item=find(id);
        if(item==null||pending!=null||selected(item))return;
        if(service!=Calls.service||Calls.current==null)return;
        pending=item;int request=++ticket;
        main.postDelayed(timeout,6500);
        changed();
        try{
            if(Build.VERSION.SDK_INT>=34&&item.endpoint!=null)Modern.request(this,item,request);
            else service.setAudioRoute(item.route);
        }catch(RuntimeException unavailable){fail(request);}
    }

    @android.annotation.TargetApi(34)
    static final class Modern {
        static Option option(CallEndpoint endpoint){
            if(endpoint==null)return null;
            int route;
            switch(endpoint.getEndpointType()){
                case CallEndpoint.TYPE_EARPIECE:route=ROUTE_EARPIECE;break;
                case CallEndpoint.TYPE_SPEAKER:route=ROUTE_SPEAKER;break;
                case CallEndpoint.TYPE_WIRED_HEADSET:route=ROUTE_WIRED_HEADSET;break;
                case CallEndpoint.TYPE_BLUETOOTH:route=ROUTE_BLUETOOTH;break;
                default:return null;
            }
            String title=legacy(route).label;
            if(route==ROUTE_BLUETOOTH&&!android.text.TextUtils.isEmpty(endpoint.getEndpointName()))
                title=endpoint.getEndpointName().toString();
            return new Option(route,endpoint.getIdentifier().toString(),title,endpoint);
        }
        static void available(CallOutputs out,List<CallEndpoint> endpoints){
            out.options.clear();
            for(CallEndpoint e:endpoints){
                Option item=option(e);
                if(item!=null&&out.find(item.id)==null)out.options.add(item);
            }
            if(out.options.isEmpty()&&out.lastAudio!=null){
                out.modern=false;out.audio(out.lastAudio);return;
            }
            out.modern=true;
            out.active=option(out.service.getCurrentCallEndpoint());
            // The list can arrive before the current endpoint. Telecom already named the route, so nothing changed.
            if(out.active==null&&out.lastAudio!=null)out.active=named(out,out.lastAudio.getRoute());
            out.changed();
        }
        /** The only endpoint of this type. Bluetooth is never matched by type, as it could be another device. */
        private static Option named(CallOutputs out,int route){
            Option found=null;
            for(Option item:out.options)if(item.route==route){
                if(found!=null||route==ROUTE_BLUETOOTH)return null;
                found=item;
            }
            return found;
        }
        static void request(CallOutputs out,Option item,int request){
            out.service.requestCallEndpointChange((CallEndpoint)item.endpoint,out.service.getMainExecutor(),
                new OutcomeReceiver<Void,CallEndpointException>(){
                    public void onResult(Void unused){
                        if(request!=out.ticket)return;
                        out.active=option(out.service.getCurrentCallEndpoint());
                        out.changed();
                    }
                    public void onError(CallEndpointException error){out.fail(request);}
                });
        }
    }
}

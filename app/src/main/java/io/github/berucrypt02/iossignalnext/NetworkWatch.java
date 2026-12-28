package io.github.berucrypt02.iossignalnext;

import android.annotation.SuppressLint;
import android.content.*;
import android.net.*;
import android.os.*;
import java.util.*;

/** One observer per SystemUI process. Network callbacks run on a private handler. */
@SuppressLint("MissingPermission") // Connectivity calls use the host SystemUI process and permissions.
final class NetworkWatch {
    interface Listener { void changed(boolean wifi,boolean cell,boolean vpn); }
    private final Handler main;
    private final Listener listener;
    private volatile Handler worker;
    private ConnectivityManager cm;
    private PowerManager power;
    private Context context;
    private int sampledNetwork=-1;
    private record Sample(String description,long elapsed){}
    private volatile Sample latest;
    String lastSample(){
        Sample value=latest;
        return value==null?"No recheck yet":value.description+" ("+(SystemClock.elapsedRealtime()-value.elapsed)+" ms ago)";
    }
    private volatile java.util.concurrent.Callable<Boolean> security;
    private Boolean secured;
    volatile boolean usingController;
    private int last=-1;
    private static final int WIFI=1, CELL=2, VPN=4;
    private final Map<Network,Integer> matches=new HashMap<>();
    private final Runnable verify=this::sample;
    private final Runnable repeat=()->{
        if(power!=null&&!power.isInteractive())return;
        sample();
        schedule();
    };
    private void schedule(){
        worker.removeCallbacks(repeat);
        worker.postDelayed(repeat,12000);
    }
    NetworkWatch(Handler main,Listener listener){this.main=main;this.listener=listener;}
    void securityChanged(java.util.concurrent.Callable<Boolean> state){
        security=state;
        Handler h=worker;
        if(h!=null){
            h.removeCallbacks(checkSecurity);
            h.post(checkSecurity);
            signal();
        }
    }
    private final Runnable checkSecurity=()->{readSecurity();publish("VPN state callback");};
    private void readSecurity(){
        try{
            java.util.concurrent.Callable<Boolean> state=security;
            secured=state==null?null:state.call();
        }catch(Throwable ignored){ModuleLog.error("VPN controller",ignored);secured=null;}
        if(usingController!=(secured!=null))ModuleLog.event("VPN source",secured!=null?"System controller":"Network callback");
        usingController=secured!=null;
    }
    void start(Context context){
        if(worker!=null)return;
        Context app=context.getApplicationContext();
        if(app==null)return;
        this.context=app;
        cm=app.getSystemService(ConnectivityManager.class);
        if(cm==null)return;
        power=app.getSystemService(PowerManager.class);
        HandlerThread thread=new HandlerThread(StartupLog.TAG+"-net",android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        worker=new Handler(thread.getLooper());
        worker.post(()->{
            ProcessDiagnostics.exits(app);
            try{
                NetworkRequest request=new NetworkRequest.Builder().clearCapabilities()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN).build();
                cm.registerNetworkCallback(request,changes,worker);
            }catch(RuntimeException ignored){ModuleLog.error("Network callback registration",ignored);}
            try{
                IntentFilter events=new IntentFilter(Intent.ACTION_SCREEN_ON);
                events.addAction(Intent.ACTION_USER_PRESENT);
                events.addAction(Intent.ACTION_SCREEN_OFF);
                events.addAction(Intent.ACTION_BATTERY_CHANGED);
                app.registerReceiver(new BroadcastReceiver(){
                    public void onReceive(Context ctx,Intent intent){
                        if(Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())){
                            int level=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
                            int scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
                            ModuleLog.event("Battery","level="+(scale>0&&level>=0?level*100/scale:"unknown")+
                                " status code="+intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1)+
                                " power source="+intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1));
                            return;
                        }
                        ModuleLog.event("Screen",Intent.ACTION_SCREEN_OFF.equals(intent.getAction())?"Off":
                            Intent.ACTION_USER_PRESENT.equals(intent.getAction())?"Unlocked":"On");
                        if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction()))worker.removeCallbacks(repeat);
                        else {
                            // Sample on the worker now, then verify after callbacks settle.
                            sample();
                            signal();
                            schedule();
                        }
                    }
                },events,null,worker,Context.RECEIVER_NOT_EXPORTED);
            }catch(RuntimeException ignored){ModuleLog.error("Screen state listener",ignored);}
            sample();schedule();
        });
    }
    // Coalesce SystemUI security changes and re-read after network handover.
    void preview(Context context,Intent message,Runnable deliver){
        Handler h=worker;
        if(h==null){deliver.run();return;}
        h.post(()->{
            Bundle radio=new Bundle();
            RadioStatus.read(context,radio);
            radioEvent(radio);
            message.putExtras(radio);
            main.post(deliver);
        });
    }
    void signal(){
        Handler h=worker;
        if(h==null)return;
        h.removeCallbacks(verify);
        h.postDelayed(verify,180);
    }
    private int flags(NetworkCapabilities c){
        if(c==null)return 0;
        // A VPN can advertise all its underlying transports as well.
        if(c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return VPN;
        if(!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))return 0;
        if(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                &&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED))return WIFI;
        // IMS, MMS and emergency networks must not enable the large label.
        if(c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                &&c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))return CELL;
        return 0;
    }
    private static void radioEvent(Bundle radio){
        ModuleLog.event("Radio sample","airplane mode="+radio.getBoolean("flight")+" primary SIM="+radio.getInt("level0",-1)
            +" secondary SIM="+radio.getInt("level1",-1)+" network type="+radio.getString("network","unknown")
            +" roaming="+(radio.containsKey("roaming")?radio.getBoolean("roaming"):"unknown"));
    }
    private void publish(String source){
        int bits=0;
        for(int v:matches.values())bits|=v;
        // SystemUI knows which user profiles have a VPN. A lingering network
        // handle during teardown cannot override an explicit controller result.
        if(secured!=null)bits=secured?(bits|VPN):(bits&~VPN);
        if(last==bits)return;
        DisplayHistory.network.add(source+" Wi-Fi="+((bits&WIFI)!=0)+" mobile data="+((bits&CELL)!=0)+" VPN="+((bits&VPN)!=0));
        last=bits;
        int result=bits;
        main.post(()->listener.changed((result&WIFI)!=0,(result&CELL)!=0,(result&VPN)!=0));
    }
    private final ConnectivityManager.NetworkCallback changes=new ConnectivityManager.NetworkCallback(){
        @Override public void onAvailable(Network n){signal();}
        @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities c){
            int value=flags(c);
            Integer old=matches.put(n,value);
            if(old==null||old!=value){
                if(value==WIFI)DisplayHistory.network.add("Wi-Fi callback internet capability="+c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    +" validated="+c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
                publish("Capabilities callback");signal();
            }
        }
        @Override public void onLost(Network n){matches.remove(n);publish("Network lost");signal();}
    };
    @SuppressWarnings("deprecation")
    private void sample(){
        // Never make synchronous network queries from a NetworkCallback.
        try{
            Map<Network,Integer> now=new HashMap<>();
            Network active=null;
            String route="unknown";
            try{
                active=cm.getActiveNetwork();
                if(active==null)route="none";
            }catch(RuntimeException ignored){/* Missing route information must not affect the display decision. */}
            int wifiState=0;
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities c=cm.getNetworkCapabilities(n);
                if(c==null)continue;
                if(n.equals(active))route=c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN":
                    c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":
                    c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"mobile data":"other";
                int value=flags(c);
                now.put(n,value);
                if(value==WIFI){
                    wifiState|=1;
                    if(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))wifiState|=2;
                    if(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))wifiState|=4;
                }
            }
            String description="default network="+route+" Wi-Fi detected="+(wifiState!=0)+
                (wifiState==0?"":" Wi-Fi internet capability="+((wifiState&2)!=0)+" validated="+((wifiState&4)!=0));
            Sample previous=latest;
            latest=new Sample(description,SystemClock.elapsedRealtime());
            if(previous==null||!description.equals(previous.description))DisplayHistory.network.add("Recheck "+description);
            matches.clear();matches.putAll(now);readSecurity();publish("Network recheck");
            if(sampledNetwork!=last){
                sampledNetwork=last;
                Bundle radio=new Bundle();
                RadioStatus.read(context,radio);
                radioEvent(radio);
            }
        }catch(RuntimeException ignored){ModuleLog.error("Network sample",ignored);}
    }
}

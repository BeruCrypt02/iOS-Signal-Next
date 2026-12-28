package io.github.berucrypt02.iossignalnext;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import io.github.libxposed.service.*;
import io.noties.markwon.*;
import io.noties.markwon.core.MarkwonTheme;
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin;
import java.util.*;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.time.LocalDate;

public abstract class Screen extends androidx.activity.ComponentActivity {
    static volatile XposedService service;
    static volatile int matched=-1;
    static volatile boolean runningStyle;
    static volatile boolean textReached;
    static volatile String styleStatus="";
    private static WeakReference<Screen> active=new WeakReference<>(null);
    private static boolean attached;
    private static final XposedServiceHelper.OnServiceListener sink=new XposedServiceHelper.OnServiceListener(){
        public void onServiceBind(XposedService s){service=s;ModuleLog.event("Framework","Connected");notifyScreen();}
        public void onServiceDied(XposedService s){if(service==s){service=null;matched=-1;ModuleLog.event("Framework","Disconnected");}notifyScreen();}
        private void notifyScreen(){
            Screen a=active.get();
            if(a!=null)a.main.post(()->{if(a.visible){a.refreshPage();a.scheduleCheck();}});
        }
    };
    final Handler main=new Handler(Looper.getMainLooper());
    boolean night,visible;
    Appearance appearance;
    final GlassDialogs dialogs=new GlassDialogs();
    SharedPreferences local;
    private String pending="";
    private int mode;
    static final int AUTO=0,MANUAL=1;
    private final Runnable auto=()->{
        if(!visible||mode==MANUAL)return;
        if(autoEnabled())probe(AUTO);
    };
    private final Runnable timeout=()->failed(getString(R.string.system_timeout));
    private static volatile boolean rootBusy;
    private static volatile int systemPid;
    static String protection="";
    void readProtection(Intent intent){
        if(!intent.hasExtra(Protection.NOTICE))return;
        String message=intent.getStringExtra(Protection.NOTICE);
        if(message==null||message.length()>2048)return;
        systemPid=intent.getIntExtra(Protection.PID,0);
        if(message.equals(protection))return;
        protection=message;
        refreshPage();
    }
    private void rootRestart(){
        if(rootBusy){toast(getString(R.string.restarting));return;}
        rootBusy=true;
        new Thread(()->{
            try{
                XposedService s=service;
                if(s!=null&&systemPid>0)s.getRemotePreferences(Protocol.CHANNEL).edit()
                    .putInt(Protection.RESTART_PID,systemPid)
                    .putLong(Protection.RESTART,SystemClock.elapsedRealtime()).commit();
            }catch(Exception e){ModuleLog.error("Mark manual restart",e);}
            // Fixed command, no intent extras, user input or package arguments.
            String result=getString(R.string.root_denied);
            try{
                java.lang.Process proc=new ProcessBuilder("su","-c",
                    "[ \"$(id -u)\" = 0 ] || exit 1; p=$(pidof com.android.systemui); case \"$p\" in ''|*[!0-9]*) exit 2;; esac; "+
                    "[ \"$p\" -gt 1 ] && [ \"$(tr -d '\\000' < /proc/$p/cmdline)\" = com.android.systemui ] "+
                    "&& [ \"$(getprop sys.boot_completed)\" = 1 ] && kill -TERM \"$p\" || exit 3; "+
                    "for i in 1 2 3 4 5 6 7 8; do sleep 1; n=$(pidof com.android.systemui); "+
                    "if [ -n \"$n\" ] && [ \"$n\" != \"$p\" ]; then exit 0; fi; done; exit 4").start();
                if(!proc.waitFor(35,java.util.concurrent.TimeUnit.SECONDS)){proc.destroy();result=getString(R.string.root_timeout);}
                else if(proc.exitValue()==0||proc.exitValue()==4){
                    result=getString(proc.exitValue()==0?R.string.restart_success:R.string.restart_unknown);
                }
                else if(proc.exitValue()==2||proc.exitValue()==3)result=getString(R.string.restart_cancelled);
            }catch(Exception ignored){ModuleLog.error("Restart System UI",ignored);}
            String note=result;
            main.post(()->{rootBusy=false;if(visible){toast(note);scheduleCheck();}});
        },"ScopeRestart").start();
    }
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            try{
                if(pending.isEmpty()||!pending.equals(i.getStringExtra("probe")))return;
                String summary=i.getStringExtra("summary");
                if(summary==null||summary.length()>Protocol.SUMMARY_LIMIT)return;
                // Recover the current start on ROMs that block the early broadcasts.
                StartupReceiver.record(c,i.getStringExtra("startup"));
                String display=i.getStringExtra("displayDetails");
                if(display!=null&&!display.isEmpty()&&display.length()<=Protocol.DISPLAY_LIMIT)
                    summary+="\n\n"+display;
                String clock=i.getStringExtra("clockDetails");
                if(clock!=null&&!clock.isEmpty()&&clock.length()<=Protocol.CLOCK_LIMIT)
                    summary+="\n\n"+clock;
                String module=i.getStringExtra("moduleDetails");
                if(module!=null&&!module.isEmpty()&&module.length()<=Protocol.MODULE_LIMIT)
                    summary+="\n\n"+module;
                else if(mode==MANUAL)summary+="\n\nFull module diagnostics missing. Check that System UI loaded the latest module.";
                pending="";main.removeCallbacks(timeout);
                boolean version=BuildConfig.VERSION_NAME.equals(i.getStringExtra("version"));
                if(version)readProtection(i);
                matched=version&&!Protection.BOOT.equals(protection)?i.getIntExtra("features",0)&Match.ALL:-1;
                runningStyle=i.getBooleanExtra("style",false);
                textReached=version&&i.getBooleanExtra("textReached",false);
                styleStatus=version?i.getStringExtra("styleStatus"):"";
                boolean ok=matched==Match.ALL&&i.getBooleanExtra("ok",false);
                String result=version?Match.status(matched):getString(R.string.outdated_module);
                if(version&&!i.getBooleanExtra("styleOk",false))result+=" · "+styleStatus;
                if(version&&!protection.isEmpty())result="Protection active · "+protection;
                finishProbe(ok,result,summary);
            }catch(Throwable error){ModuleLog.error("Receive diagnostics",error);failed(getString(R.string.module_response_error));}
        }
    };
    private void failed(String why){
        matched=-1;
        pending="";main.removeCallbacks(timeout);
        finishProbe(false,why,"");
    }
    boolean autoEnabled(){return local.getBoolean("auto",true);}
    void scheduleCheck(){
        main.removeCallbacks(auto);
        if(autoEnabled())main.postDelayed(auto,service==null?2200:450);
    }
    void probe(int purpose){
        if(!visible)return;
        main.removeCallbacks(auto);main.removeCallbacks(timeout);
        mode=purpose;pending="";
        if(purpose==MANUAL)onCollecting();
        try{
            XposedService s=service;
            if(s==null){failed(getString(R.string.framework_disconnected));return;}
            if(!s.getScope().contains(Protocol.SYSTEM)){failed(getString(R.string.scope_missing));return;}
            pending=UUID.randomUUID().toString();
            main.postDelayed(timeout,purpose==MANUAL?5000:2700);
            s.getRemotePreferences(Protocol.CHANNEL).edit().putBoolean("manual",purpose==MANUAL).putString("probe",pending).apply();
        }catch(Throwable e){ModuleLog.error("Diagnostic channel",e);failed(getString(R.string.framework_error,e.getClass().getSimpleName()));}
    }
    private void finishProbe(boolean ok,String result,String details){
        int task=mode;mode=AUTO;pending="";main.removeCallbacks(timeout);
        ModuleLog.event("Compatibility check",(task==MANUAL?"Manual: ":"Automatic: ")+result);
        if(task==MANUAL||(!ok&&autoEnabled()&&(local.getString("report","").isEmpty()
                ||!result.equals(local.getString("result",""))||System.currentTimeMillis()-local.getLong("last",0)>120000))){
            String time=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT).format(new Date());
            String report=getString(R.string.title)+" "+BuildConfig.VERSION_NAME+" · "+(task==MANUAL?"Manual report":"Automatic diagnostics")+"\n"+time+
                "\n\nResult\n"+result+"\n\nEnvironment\n"+environment()+"\n\nModule settings\n"+settings()+
                (details.isEmpty()?"":"\n\nSystem UI response\n"+details);
            local.edit().putString("report",report).putString("stamp",time).putString("result",result)
                .putLong("last",System.currentTimeMillis()).remove("survey").apply();
            Survey.inspect(getApplicationContext(),local,report,()->main.post(()->{
                Screen current=active.get();
                if(current instanceof Details&&current.visible)current.refreshPage();
            }));
        }
        onResult(ok,result);
    }
    void onResult(boolean ok,String result){}
    void onCollecting(){}
    void refreshPage(){}
    String framework(){
        try{
            XposedService s=service;
            return s==null?getString(R.string.not_connected):s.getFrameworkName()+" "+s.getFrameworkVersion()+" ("+s.getFrameworkVersionCode()+") · API "+s.getApiVersion();
        }catch(Throwable e){ModuleLog.error("Framework version",e);return getString(R.string.unknown_version);}
    }
    String systemVersion(){
        try{
            android.content.pm.PackageInfo p=getPackageManager().getPackageInfo(Protocol.SYSTEM,0);
            return p.versionName+" ("+p.getLongVersionCode()+")";
        }catch(Exception e){ModuleLog.error("System UI version",e);return getString(R.string.read_error);}
    }
    String device(){return DeviceNames.current();}
    String androidVersion(){return "Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT;}
    String environment(){
        return device()+"  "+Build.DEVICE+"\n"+androidVersion()+"\nBuild  "+Build.DISPLAY+"\nSystem UI  "+systemVersion()+
            "\nCompatibility  "+(matched<0?"No match results yet":Match.status(matched))+
            "\nFramework  "+framework()+"\nSecurity patch  "+Build.VERSION.SECURITY_PATCH+"\nDisplay density  "+getResources().getDisplayMetrics().densityDpi+" dpi";
    }
    String settings(){
        try{
            XposedService s=service;if(s==null)return "Settings unavailable: framework disconnected";
            String scope=s.getScope().contains(Protocol.SYSTEM)?"Selected":"Not selected";
            SharedPreferences p=s.getRemotePreferences("icons");
            Tuning tuning=new Tuning();
            tuning.read(o->p.getInt(o.key,o.initial));
            int slots=Protocol.ClockSlot.selection(p.getInt(Protocol.CLOCK_SLOTS,-1),p.getInt(Protocol.LEGACY_CLOCK_SLOTS,0));
            StringJoiner badges=new StringJoiner(", ");
            for(Protocol.ClockSlot slot:Protocol.ClockSlot.values())if((slot.bit&slots)!=0)badges.add(slot.glyph.title);
            return "System UI  "+scope+"\nBuilt-in icons="+p.getBoolean("style",true)+"\nHide badges="+p.getBoolean("hide",true)+"  Large labels="+p.getBoolean("large",true)
                +"\nHide arrows="+p.getBoolean("arrows",true)+"  Merge VPN="+p.getBoolean("merge",true)
                +"\nSF Pro network="+p.getBoolean(Protocol.APPLE_RAT,false)+"  SF Pro battery="+p.getBoolean(Protocol.APPLE_BATTERY,false)
                +"\nImmersive gesture bar="+p.getBoolean(Protocol.IMMERSIVE_NAV,false)
                +"  Length="+p.getInt(Protocol.HANDLE_LENGTH,Protocol.LENGTH_DEFAULT)+" dp"
                +"  Bottom gap="+p.getInt(Protocol.HANDLE_BOTTOM,Protocol.BOTTOM_DEFAULT)/10f+" dp"
                +"\nCharging bolt="+(p.getBoolean("inside",false)?"Inside":"Outside")+"\nLayout  "+tuning.summary()
                +"\nClock icons="+badges.setEmptyValue("Off")+"  Automatic location="+p.getBoolean(Protocol.AUTO_LOCATION,true)
                +"  Idle icon="+Protocol.Symbol.custom(p.getString(Protocol.CUSTOM,"NONE")).title
                +"\nFollow focus modes="+p.getBoolean(Protocol.FOCUS,false)+"  Clock backgrounds="+p.getBoolean(Protocol.CAPSULES,false)
                +"  Animate icons="+p.getBoolean(Protocol.ANIMATE,true)+"  Hide notifications="+p.getBoolean(Protocol.HIDE_APPS,false);
        }catch(Throwable e){ModuleLog.error("Read settings",e);return "Read failed · "+e.getClass().getSimpleName();}
    }
    void confirm(String title,String message,String button,Runnable run){
        dialogs.confirm(title,message,button,run,null);
    }
    void confirm(String title,String message,String button,Runnable run,View extra){
        dialogs.confirm(title,message,button,run,extra);
    }
    void confirm(String title,String button,Runnable run,View header,View extra){
        dialogs.confirm(title,button,run,header,extra);
    }
    void restart(){
        if(rootBusy){toast(getString(R.string.restarting));return;}
        confirm(getString(R.string.restart_title),getString(R.string.restart_body),getString(R.string.restart_action),this::rootRestart);
    }
    void diagnostics(){startActivity(new Intent(this,Details.class));}
    static final Releases.CheckSchedule releaseChecks=new Releases.CheckSchedule();
    void refreshUpdate(){}
    void checkRelease(boolean manual){
        if(manual)toast(getString(R.string.checking_updates));
        if(!releaseChecks.start(manual,LocalDate.now()))return;
        ModuleLog.event("Update check",manual?"Manual":"Automatic");
        SharedPreferences prefs=local;
        new Thread(()->{
            Releases result=Releases.latest();
            new Handler(Looper.getMainLooper()).post(()->{
                ModuleLog.event("Update check",result.error==null?"Success":"Failed");
                boolean requested=releaseChecks.finish();
                // Save even if the user left the app. A failed check keeps the previous update.
                if(result.error==null){
                    boolean newer=result.newerThan(BuildConfig.VERSION_NAME);
                    prefs.edit().putString("releaseUrl",newer?result.url:null)
                        .putString("releaseNotes",newer?result.notes:null).apply();
                }
                Screen page=active.get();
                if(page==null||!page.visible||page.isFinishing()||page.isDestroyed())return;
                if(requested)page.showRelease(result);
                page.refreshUpdate();
            });
        },"ReleaseCheck").start();
    }
    void showRelease(Releases result){
        if(result.error!=null){
            if(dialogs.busy())toast(result.error);
            else confirm(getString(R.string.check_updates),result.error,getString(R.string.open_releases),
                ()->openWebLink(Releases.WEB));
            return;
        }
        if(!result.newerThan(BuildConfig.VERSION_NAME)){
            toast(getString(R.string.no_updates,BuildConfig.VERSION_NAME));
            return;
        }
        if(dialogs.busy())return;
        TextView notes=new TextView(this);
        Palette palette=appearance.getPalette();
        notes.setTextSize(14);notes.setTextColor(palette.getPreviewInk());
        notes.setIncludeFontPadding(false);
        notes.setLineSpacing(2f,1.12f);
        int notePadding=Math.round(4*getResources().getDisplayMetrics().density);
        int blockMargin=Math.round(5*getResources().getDisplayMetrics().density);
        notes.setPadding(notePadding,0,notePadding,notePadding);
        notes.setLinkTextColor(palette.getMonochrome()?palette.getPreviewInk():night?0xff95c5ff:0xff1265cf);
        if(result.notes.isBlank())notes.setText(getString(R.string.no_notes));
        else try{
            Markwon.builder(this)
                .usePlugin(StrikethroughPlugin.create())
                .usePlugin(new AbstractMarkwonPlugin(){
                    @Override public void configureTheme(MarkwonTheme.Builder builder){
                        builder.blockMargin(blockMargin).headingBreakHeight(0)
                            .headingTextSizeMultipliers(new float[]{1.22f,1.12f,1.06f,1.03f,1.01f,1f});
                    }
                    @Override public void configureConfiguration(MarkwonConfiguration.Builder builder){
                        builder.linkResolver((view,link)->openWebLink(link));
                    }
                }).build().setMarkdown(notes,result.notes);
        }catch(RuntimeException malformed){ModuleLog.error("Release notes",malformed);
            notes.setText(result.notes);
        }
        dialogs.confirm(getString(R.string.release_title,result.version),
            getString(R.string.release_installed,BuildConfig.VERSION_NAME),
            getString(result.apk?R.string.download_apk:R.string.view_release),()->openWebLink(result.url),notes);
        local.edit().putString("releaseShown",result.version).apply();
    }
    void openWebLink(String link){
        android.net.Uri uri=android.net.Uri.parse(link);
        if(uri.getHost()==null||!("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))){
            toast(getString(R.string.invalid_link));
            return;
        }
        try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}
        catch(ActivityNotFoundException|SecurityException e){ModuleLog.error("Web link",e);toast(getString(R.string.link_failed));}
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        DeviceNames.prepare();
        local=getSharedPreferences("diagnostics",MODE_PRIVATE);
        night=(getResources().getConfiguration().uiMode&48)==32;
        appearance=new Appearance(local,night);
        getWindow().getDecorView().setFilterTouchesWhenObscured(true);
        if(!attached){
            attached=true;
            ProcessDiagnostics.app(local);
            XposedServiceHelper.registerListener(sink);
        }
    }
    @Override protected void onResume(){
        super.onResume();visible=true;active=new WeakReference<>(this);
        ModuleLog.event("Foreground screen",getClass().getSimpleName());
        registerReceiver(receiver,new IntentFilter(Protocol.RESPONSE),Context.RECEIVER_EXPORTED);
        refreshPage();scheduleCheck();
    }
    @Override protected void onPause(){
        visible=false;pending="";mode=AUTO;main.removeCallbacksAndMessages(null);
        unregisterReceiver(receiver);super.onPause();
    }
}

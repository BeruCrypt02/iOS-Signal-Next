package io.github.berucrypt02.iossignalnext;
import android.app.Application;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import java.lang.ref.WeakReference;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Main extends XposedModule {
    private static final String PKG = Protocol.SYSTEM, TAG = StartupLog.TAG;
    private StartupLog startup;
    private final StringJoiner skipped=new StringJoiner(", ");
    private StatusStyle style;
    private boolean styleEnabled;
    private final Map<String,String> hooks=new LinkedHashMap<>();
    private volatile boolean arrowsSeen;
    private boolean initialized, textHook, arrowHook, wifiHook, vpnHook, mobileHook;
    private boolean mobileLayout, wifiLayout, mobileMismatch, wifiMismatch;
    private final Tuning tuning=new Tuning();
    private final StatusFonts fonts=new StatusFonts(this::getModuleApplicationInfo);
    private final PlainMobile plain=new PlainMobile(tuning,fonts);
    private final StatusClock clocks=new StatusClock(tuning);
    private final ClockIcons clockIcons=new ClockIcons(clocks);
    private StatusReturn statusReturn;
    private Runnable refreshReturn;
    private final IconLayout icons=new IconLayout(tuning,this::hasLabel,()->style!=null&&!Protection.Feature.STYLE.paused()&&this.hide);
    private boolean hasLabel(ViewGroup host){
        PlainMobile.Row row=plain.row(host);
        return row!=null?row.drawn:mobileViews.contains(host)&&largeOnRow(host);
    }
    private boolean plainHook;
    private volatile boolean roamSeen;
    private Object roamState;
    private Method mobileVisible,mobileTint;
    private Battery battery;
    private boolean batteryHook,inside;
    private int batteryWeight;
    private int features(){
        int result=Match.features(textHook,getRat!=null,mobileHook&&!mobileMismatch,
            arrowHook,wifiHook&&!wifiMismatch,vpnHook,batteryHook);
        return plainHook?plain.features(result):result;
    }
    private boolean merging(){return !Protection.Feature.VPN.paused()&&merge&&wifiHook&&vpnHook&&wifiLayout&&!wifiMismatch;}
    private void refreshVpn(){
        for(View v:new ArrayList<>(vpnViews)){
            if(v!=null){v.requestLayout();v.invalidate();if(v.getParent()!=null)v.getParent().requestLayout();}
        }
    }
    private String lastProbe="";
    private SharedPreferences channel;
    private final SharedPreferences.OnSharedPreferenceChangeListener commands=(p,k)->{
        if(Protocol.SESSION.equals(k))this.ui.post(this::subscribePreview);
        else this.ui.post(this::command);
    };
    private String moduleDetails(){
        StringBuilder out=new StringBuilder("Fonts and rendering · px\n").append(fonts.report(ratWeight,batteryWeight))
            .append("\nStacked network type  ").append(labelPaint==null?"Not drawn":labelPaint.report())
            .append("\nSingle-row network type  ").append(plain.paintReport());
        if(batteryHook)try{out.append(battery.details());}catch(Exception e){ModuleLog.error("Battery snapshot",e);}
        out.append("\nVPN merge eligible=").append(merging()&&wifi&&vpn).append(" badge hosts=").append(signals.size());
        for(View icon:vpnViews)if(icon!=null&&icon.isAttachedToWindow())
            out.append("\nOriginal VPN icon ").append(LayoutReport.key(icon)).append(" shown=").append(icon.isShown())
                .append(" α=").append(icon.getAlpha());
        if(style!=null)out.append("\n\n").append(style.usage());
        var format=new java.text.SimpleDateFormat("HH:mm:ss.SSS",Locale.ROOT);
        out.append("\n\nLarge network type label · Only the latest entry per state is shown. The system may reuse a previous frame.");
        plain.appendLatest(out,format);
        for(ViewGroup host:mobileViews){
            if(host==null||!host.isAttachedToWindow())continue;
            Gap g=gapOf(host);
            if(g!=null)g.pre.appendLatest(out,format);
            DisplayHistory.Track draw=stackedDraws.get(host);
            if(draw!=null)draw.appendLatest(out,format);
            if(g!=null)out.append("\nNetwork handover ").append(LayoutReport.key(host)).append(" managed=").append(g.managed)
                .append(" Wi-Fi slot occupied=").append(g.measuredWifi).append(" reserved=").append(g.reserved)
                .append(" correction=").append(g.applied).append(" waiting=").append(g.waiting()).append(" pre-draw ready=").append(g.labelShown);
        }
        return out.toString();
    }
    private String previewToken="";
    private long previewUntil;
    private final Runnable samplePreview=this::sendPreview;
    private void subscribePreview(){
        ui.removeCallbacks(samplePreview);
        previewToken=channel.getString(Protocol.SESSION,"");
        if(previewToken.length()!=36)return;
        previewUntil=SystemClock.elapsedRealtime()+15000;
        sendPreview();
    }
    private void sendPreview(){
        String token=previewToken;
        if(!initialized||SystemClock.elapsedRealtime()>=previewUntil)return;
        try{
            Application app=(Application)Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
            if(app==null)return;
            Intent response=new Intent(Protocol.PREVIEW).setPackage(Protocol.APP).putExtra(Protocol.SESSION,token)
                .putExtra(Protection.NOTICE,Protection.notice()).putExtra(Protection.PID,android.os.Process.myPid())
                .putExtra("wifi",wifi).putExtra("vpn",vpn).putExtra("cell",cell);
            String label=Protection.Feature.PLAIN.paused()?"":plain.visibleNetwork();
            response.putExtra("rat",label.isEmpty()?rat:label);
            if(batteryHook)try{battery.preview(response);}catch(Throwable ignored){ModuleLog.error("Battery preview",ignored);}
            try{clockIcons.preview(response);}catch(Throwable ignored){ModuleLog.error("Clock preview",ignored);}
            watch.preview(app,response,()->{
                if(!token.equals(previewToken)||SystemClock.elapsedRealtime()>=previewUntil)return;
                try{app.sendBroadcast(response);}catch(RuntimeException ignored){ModuleLog.error("Preview broadcast",ignored);}
                ui.postDelayed(samplePreview,1200);
            });
        }catch(Throwable ignored){ModuleLog.error("Preview data",ignored);}
    }
    private String lastClear="";
    private void command(){
        try{
            if(!initialized)return;
            String clear=channel.getString("clearLogs","");
            if(!clear.isEmpty()&&!clear.equals(lastClear)){
                lastClear=clear;
                ModuleLog.clear();
                DisplayHistory.clear();
                clocks.diagnostics.clear();
            }
            String nonce=channel.getString("probe","");
            if(nonce.length()!=36||nonce.equals(lastProbe))return;
            Application app=(Application)Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
            if(app==null)return;
            StringBuilder lines=new StringBuilder();
            int mask=features();
            boolean styleOk=!styleEnabled||(style!=null&&style.complete());
            String protection=Protection.notice();
            boolean ok=mask==Match.ALL&&prefs!=null&&styleOk&&protection.isEmpty();
            if(!protection.isEmpty())lines.append("Runtime protection\n").append(protection).append('\n');
            String styleStatus=!styleEnabled?"Disabled":style==null?"Could not load icons":style.summary();
            lines.append("Built-in icons  ").append(style==null?styleStatus:style.report()).append('\n');
            lines.append("Matched interfaces  ").append(Integer.bitCount(mask)).append("/").append(Match.COUNT).append('\n');
            String[] labels={"Hide small labels","Large network type label","Hide data arrows","Merge VPN badge","Battery layout"};
            for(int n=0;n<labels.length;n++)lines.append(labels[n]).append((mask&(1<<n))!=0?"  Matched\n":"  Skipped\n");
            if(mobileMismatch)lines.append("Large network type label skipped: missing compose_view or incompatible layout\n");
            if(wifiMismatch)lines.append("VPN merge skipped: missing wifi_signal or incompatible type\n");
            lines.append("Layouts found  stacked signal=").append(mobileLayout).append("  Wi-Fi=").append(wifiLayout).append('\n');
            lines.append(plain.report()).append('\n');
            lines.append("Status bar clocks=").append(clocks.count()).append("  icon containers=").append(icons.count())
                .append("\n").append(clocks.report())
                .append("\nLayout settings  ").append(tuning.summary()).append('\n');
            lines.append("Stacked roaming hook called=").append(roamSeen).append('\n');
            lines.append("Gesture bar  ").append(navigation==null?"Not loaded":navigation.report()).append('\n');
            lines.append("Status bar back  ").append(statusReturn==null?"Not loaded":statusReturn.report()).append('\n');
            for(Map.Entry<String,String> item:hooks.entrySet()){
                lines.append(item.getKey()).append("  ").append(item.getValue()).append('\n');
            }
            lines.append("Module version  ").append(BuildConfig.VERSION_NAME)
                .append("\nSettings channel  ").append(prefs!=null?"Available":"Disconnected")
                .append("\nStacked draw history  network type=").append(textSeen.get()).append("  arrows=").append(arrowsSeen)
                .append("  Wi-Fi=").append(wifiSeen.get()).append("  dual SIM views=").append(mobileViews.size())
                .append("\nNetwork status  Wi-Fi=").append(wifi).append("  mobile data=").append(cell).append("  VPN=").append(vpn)
                .append("\nNetwork recheck  ").append(watch==null?"Not started":watch.lastSample())
                .append("\nUsing system VPN controller  ").append(watch!=null&&watch.usingController)
                .append("\nStacked network type model  ").append(lastType).append("  →  ").append(rat.isEmpty()?"none":rat)
                .append("\nStacked large label eligible  ").append(showLarge()).append("  peak spacing correction ").append(maxCorrection).append(" px")
                .append("\nRows narrowed for Live Alerts  ").append(compact.size()).append("  total adjustments ").append(compactions)
                .append("  rows with Wi-Fi ").append(wifiOnRow.size())
                .append("\nActive settings  hide=").append(hide).append(" large=").append(large)
                .append(" arrows=").append(arrows).append(" merge=").append(merge)
                .append("\nSF Pro weight (0 = system default)  network type=").append(ratWeight).append("  battery=").append(batteryWeight)
                .append("\nCharging icon  ").append(inside?"Inside battery":"Outside battery");
            if(batteryHook)lines.append("  ").append(battery.report());
            boolean collect=!ok||channel.getBoolean("manual",false);
            String clockDetails="",moduleDetails="";
            String displayDetails="";
            if(collect){
                clockIcons.captureLocation("Report collection");
                try{displayDetails=DisplayHistory.report();}catch(RuntimeException e){ModuleLog.error("Display changes",e);}
                String rendering="";
                try{rendering=moduleDetails();}catch(RuntimeException e){ModuleLog.error("Rendering snapshot",e);}
                String layout=LayoutReport.collect();
                try{clockDetails=Protocol.bounded(clocks.details(),Protocol.CLOCK_LIMIT);}
                catch(RuntimeException e){ModuleLog.error("Clock diagnostics",e);clockDetails="Clock snapshot unavailable: "+e.getClass().getSimpleName();}
                moduleDetails=Protocol.bounded(ProcessDiagnostics.lastExits()+"\n"+rendering+"\n\nSystem UI · "+ModuleLog.report()+"\n\n"+layout,Protocol.MODULE_LIMIT);
            }
            app.sendBroadcast(new Intent(Protocol.RESPONSE).setPackage(Protocol.APP)
                .putExtra(Protection.NOTICE,protection).putExtra(Protection.PID,android.os.Process.myPid())
                .putExtra("probe",nonce).putExtra("ok",ok)
                .putExtra("startup",collect&&startup!=null?startup.encode():"")
                .putExtra("version",BuildConfig.VERSION_NAME).putExtra("features",mask)
                .putExtra("textReached",plain.typeSeen||textSeen.get())
                .putExtra("style",styleEnabled).putExtra("styleOk",styleOk).putExtra("styleStatus",styleStatus)
                .putExtra("clockDetails",clockDetails)
                .putExtra("displayDetails",displayDetails)
                .putExtra("moduleDetails",moduleDetails)
                .putExtra("summary",Protocol.bounded(lines.toString(),Protocol.SUMMARY_LIMIT)));
            lastProbe=nonce;
        }catch(Throwable e){warn("Diagnostic response",e);}
    }
    private interface Installer {void install(ClassLoader cl)throws Exception;}
    private boolean install(String feature,ClassLoader cl,Installer installer){
        try{installer.install(cl);hooks.put(feature,"Ready");return true;}
        catch(Throwable e){
            skipped.add(feature+"="+e.getClass().getSimpleName());
            hooks.put(feature,"Skipped · "+Match.reason(e));warn(feature,e);return false;
        }
    }
    private final AtomicBoolean ready=new AtomicBoolean(), textSeen=new AtomicBoolean(), wifiSeen=new AtomicBoolean();
    private volatile int ratWeight;
    private volatile boolean hide=true, merge=true, wifi=false, vpn=false, cell=false, arrows=true, large=true;
    private NetworkWatch watch;
    private Object arrowState;
    private volatile String rat="";
    private Method getRat,mobileSlot;
    private Method wifiOffset,mobileOffset;
    private int maxCorrection;
    private volatile String lastType="initial";
    private final Set<ViewGroup> mobileViews=Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<ViewGroup,DisplayHistory.Track> stackedDraws=new WeakHashMap<>();
    private final Map<View,Integer> originalMargins=new WeakHashMap<>();
    private final Set<ViewGroup> wifiOnRow=Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<ViewGroup,WeakReference<Gap>> gaps=new WeakHashMap<>();
    private Gap gapOf(ViewGroup host){
        WeakReference<Gap> ref=gaps.get(host);
        return ref==null?null:ref.get();
    }
    private final Set<ViewGroup> compact=Collections.newSetFromMap(new WeakHashMap<>());
    private int compactions;
    private String rowBlock(ViewGroup host){
        String reason=largeBlock();
        if(reason!=null)return reason;
        return wifiOnRow.contains(host)?"Wi-Fi on the same row":compact.contains(host)?"Narrowed for Live Alerts":null;
    }
    private boolean largeOnRow(ViewGroup host){return rowBlock(host)==null;}
    private KeyMark.Generation labelPaint;
    private int composeId;
    private final Runnable updateMobile=this::updateMobiles;
    private Handler ui;
    private SharedPreferences prefs;
    private final Set<View> wifiViews=Collections.newSetFromMap(new WeakHashMap<View,Boolean>());
    private final Set<View> vpnViews=Collections.newSetFromMap(new WeakHashMap<View,Boolean>());
    private final KeyMark badge=new KeyMark();
    private java.lang.reflect.Field decorColor;
    private Class<?> iconType;
    private final Map<View,WeakReference<Corner>> signals=new WeakHashMap<>();
    private Object state;
    private Method readState,writeState,getSlot,visibleState,appliedTint;
    private int signalId;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,k)->ui.post(()->{
        if(refreshReturn!=null&&(k==null||k.startsWith("return_"))){
            refreshReturn.run();
            if(k!=null)return;
        }
        if(k==null||Protocol.HANDLE_LENGTH.equals(k)||Protocol.HANDLE_BOTTOM.equals(k)){
            refreshNavigation();
            if(k!=null)return;
        }
        refresh();
    });

    private void refreshNavigation(){
        if(navigation!=null)try{
            navigation.resize(prefs.getInt(Protocol.HANDLE_LENGTH,Protocol.LENGTH_DEFAULT),
                prefs.getInt(Protocol.HANDLE_BOTTOM,Protocol.BOTTOM_DEFAULT));
        }catch(RuntimeException e){warn("Reading gesture bar dimensions",e);}
    }

    private int fontWeight(Protocol.AppleFont font){
        return Protocol.AppleFont.resolve(prefs.getBoolean(font.enabled,false),prefs.getBoolean(font.custom,false),
            prefs.getInt(font.weight,Protocol.REGULAR));
    }
    private void refresh(){
        try {
            Protection.Layout.settingsChanged();
            hide=prefs.getBoolean("hide",true);
            merge=prefs.getBoolean("merge",true);
            arrows=prefs.getBoolean("arrows",true);
            ratWeight=fontWeight(Protocol.AppleFont.RAT);
            large=prefs.getBoolean("large",true);
            batteryWeight=fontWeight(Protocol.AppleFont.BATTERY);
            inside=prefs.getBoolean("inside",false);
            tuning.read(o->prefs.getInt(o.key,o.initial));
            clocks.refresh();
            clockIcons.refresh(prefs);
            if(statusReturn!=null)statusReturn.queueFit();
            icons.refresh();
            if(batteryHook)battery.settings(inside,batteryWeight);
            if(arrowState!=null)try{writeState.invoke(arrowState,Boolean.valueOf(arrows));}catch(Throwable e){warn("Data arrow settings",e);}
            updateMobiles();
            watch.signal();
            refreshVpn();
            redraw();
            ModuleLog.event("Active settings","hide="+hide+" large="+large+" hideArrows="+arrows+" mergeVPN="+merge+
                " weights="+ratWeight+"/"+batteryWeight+" inside="+inside);
            tuning.logLayout();
            Log.i(TAG,"settings hide="+hide+" merge="+merge);
        } catch(Throwable e){warn("Applying settings",e);}
    }
    private static void warn(String stage,Throwable e){
        ModuleLog.error(stage,e);
        Log.w(TAG,stage+" skipped: "+e.getClass().getSimpleName());
    }
    private void redraw(){
        for(View v:new ArrayList<>(wifiViews)) if(v!=null){
            if(v instanceof ViewGroup)attach((ViewGroup)v);
            v.invalidate();
            v.postInvalidateOnAnimation();
            invalidateSignal(v);
        }
    }
    private void invalidateSignal(View host){
        WeakReference<Corner> ref=signals.get(host);
        Corner mark=ref==null?null:ref.get();
        if(mark!=null){mark.invalidateSelf();mark.img.postInvalidateOnAnimation();}
    }
    private void networkChanged(boolean w,boolean c,boolean v){
        wifi=w;cell=c;vpn=v;
        DisplayHistory.network.add("System UI received Wi-Fi="+w+" mobile data="+c+" VPN="+v);
        ModuleLog.event("Network","Wi-Fi="+w+" mobile data="+c+" VPN="+v+" controller="+(watch!=null&&watch.usingController));
        try{
            redraw();
            updateMobiles();
        }catch(Throwable e){warn("Network update",e);}
    }
    private void setupState(ClassLoader cl)throws Exception{
            Class<?> sk=Class.forName("androidx.compose.runtime.SnapshotStateKt",false,cl);
            Class<?> policy=Class.forName("androidx.compose.runtime.SnapshotMutationPolicy",false,cl);
            readState=Class.forName("androidx.compose.runtime.State",false,cl).getMethod("getValue");
            writeState=Class.forName("androidx.compose.runtime.MutableState",false,cl).getMethod("setValue",Object.class);
            arrowState=sk.getMethod("mutableStateOf",Object.class,policy).invoke(null,Boolean.valueOf(arrows),sk.getMethod("structuralEqualityPolicy").invoke(null));
            state=sk.getMethod("mutableStateOf",Object.class,policy).invoke(null,Boolean.valueOf(hide),sk.getMethod("structuralEqualityPolicy").invoke(null));
            roamState=sk.getMethod("mutableStateOf",Object.class,policy).invoke(null,Boolean.valueOf(hide),sk.getMethod("structuralEqualityPolicy").invoke(null));
    }
    private void setupText(ClassLoader cl)throws Exception{
        Class<?> owner=Match.owner(cl,PKG+".statusbar.pipeline.shared.ui.composable.OplusStackedMobileIconLayoutStrategyKt");
        Method m=Match.text(owner);
        hooks.put("Network type hook",owner.getName()+"."+m.getName());
        try{
            Method getter=m.getParameterTypes()[1].getMethod("getNetworkTypeText");
            if(Modifier.isStatic(getter.getModifiers())||!getter.getReturnType().getName().endsWith(".OplusNetworkTypeText"))
                throw new NoSuchMethodException("getNetworkTypeText → OplusNetworkTypeText");
            getter.setAccessible(true);getRat=getter;
        }catch(Throwable e){ModuleLog.error("Network type interface",e);hooks.put("Large network type label","Skipped · "+Match.reason(e));}
            hook(m).intercept(chain->{
                observeRat(chain.getArg(1));
                boolean blank=hide||showLarge();
                if(state!=null)try{blank=Boolean.TRUE.equals(readState.invoke(state));}catch(Throwable ignored){ModuleLog.error("Network type state",ignored);}
                if(textSeen.compareAndSet(false,true)) Log.i(TAG,"Compose network text reached");
                Object[] args=chain.getArgs().toArray();
                // Supply transparent Color only to the RAT label, keeping its original semantics.
                if(blank)args[2]=Long.valueOf(0L);
                args[11]=Integer.valueOf(((Integer)args[11]&~(7<<7)) | (4<<7));
                return chain.proceed(args);
            });
    }
    private void setupRoaming(ClassLoader cl)throws Exception{
        Class<?> owner=Match.owner(cl,PKG+".statusbar.pipeline.shared.ui.composable.OplusStackedMobileIconLayoutStrategyKt");
        Method m=Match.compose(owner,true);
        hook(m).intercept(chain->{
            roamSeen=true;
            boolean blank=hide;
            if(roamState!=null)try{blank=Boolean.TRUE.equals(readState.invoke(roamState));}catch(Throwable ignored){ModuleLog.error("Roaming state",ignored);}
            Object[] args=chain.getArgs().toArray();
            if(blank)args[2]=Long.valueOf(0L);
            args[8]=Integer.valueOf(((Integer)args[8]&~(7<<7))|(4<<7));
            return chain.proceed(args);
        });
    }
    private String largeBlock(){
        if(Protection.Feature.STACKED.paused())return "Paused by protection";
        if(!large)return "Disabled in settings";
        if(!mobileLayout||!textHook||getRat==null||!mobileHook||mobileMismatch)return "Layout or interface mismatch";
        return !cell?"No mobile data detected":wifi?"Wi-Fi detected":rat.isEmpty()?"Empty network type":null;
    }
    private boolean showLarge(){return largeBlock()==null;}
    private void setupPlain(ClassLoader cl)throws Exception{
        Class<?> type=Match.owner(cl,"com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarMobileView").asSubclass(ViewGroup.class);
        Method draw=Match.instance(type,true,"dispatchDraw",void.class,Canvas.class);
        hook(draw).intercept(chain->{
            PlainMobile.Row row=null;
            try{
                ViewGroup host=(ViewGroup)chain.getThisObject();
                row=plain.attach(host);
                if(row!=null)watch.start(host.getContext());
            }catch(Throwable e){warn("Single-row attachment",e);}
            Object result=chain.proceed();
            if(row!=null)try{row.draw((Canvas)chain.getArg(0));}catch(Throwable ignored){Protection.Feature.PLAIN.error("Single-row draw",ignored);}
            return result;
        });
    }
    private void setupPlainModel(ClassLoader cl)throws Exception{
        Class<?> owner;
        try{owner=Match.owner(cl,"com.oplus.systemui.statusbar.pipeline.mobile.ui.view.OplusStatusBarMobileViewBinder$Os17Binding");}
        catch(ClassNotFoundException legacy){setupImageModel(cl);return;}
        Class<?> model=Match.owner(cl,PKG+".statusbar.pipeline.mobile.domain.model.OplusNetworkTypeTextModel");
        Method bind=Match.instance(owner,true,"bindNetworkTypeText",void.class,model);
        Method getter=model.getMethod("getNetworkTypeText");
        java.lang.reflect.Field field=owner.getDeclaredField("mobileTypeText");
        if(!TextView.class.isAssignableFrom(field.getType())||!getter.getReturnType().getName().endsWith(".OplusNetworkTypeText"))
            throw new NoSuchFieldException("mobileTypeText / OplusNetworkTypeText");
        field.setAccessible(true);
        hook(bind).intercept(chain->{
            Object result=chain.proceed();
            try{
                if(field.get(chain.getThisObject()) instanceof TextView view){
                    Object value=chain.getArg(0);
                    Object raw=value==null?null:getter.invoke(value);
                    String name=raw==null?"":raw.getClass().getName();
                    plain.model(view,Protocol.label(name.substring(name.lastIndexOf('$')+1)));
                }
            }catch(Throwable ignored){ModuleLog.error("Single-row binding",ignored);}
            return result;
        });
    }
    private int typeId,aloneId;
    private void setupImageModel(ClassLoader cl)throws Exception{
        Class<?> binder=Match.owner(cl,PKG+".common.ui.binder.IconViewBinder");
        Class<?> icon=Match.owner(cl,PKG+".common.shared.model.Icon");
        Class<?> resource=Match.owner(cl,icon.getName()+"$Resource").asSubclass(icon);
        Method res=Match.instance(resource,true,"getRes",int.class);
        Method bind=Match.instance(binder,true,"bind",void.class,icon,ImageView.class);
        hook(bind).intercept(chain->{
            Object result=chain.proceed();
            if(Looper.myLooper()!=Looper.getMainLooper()||!(chain.getArg(1) instanceof ImageView image)
                    ||image.getId()==View.NO_ID)return result;
            var r=image.getResources();
            if(typeId==0){
                typeId=r.getIdentifier("mobile_type","id",PKG);
                aloneId=r.getIdentifier("mobile_type_alone","id",PKG);
            }
            if(image.getId()==0||image.getId()!=typeId&&image.getId()!=aloneId)return result;
            try{
                Object model=chain.getArg(0);
                int id=resource.isInstance(model)?(int)res.invoke(model):0;
                plain.model(image,id==0?"":Protocol.imageLabel(r.getResourceEntryName(id)));
            }catch(ReflectiveOperationException|RuntimeException e){
                plain.model(image,"");
                ModuleLog.error("Network type image binding",e);
            }
            return result;
        });
        plain.imageBinding=true;
    }
    private void observeRat(Object model){
        if(getRat==null)return;
        try{
            Object type=model==null?null:getRat.invoke(model);
            String full=type==null?"":type.getClass().getName();
            String name=full.substring(full.lastIndexOf('$')+1);
            String next=Protocol.label(name);
            if(!lastType.equals(name))DisplayHistory.network.add("Stacked model "+(name.isEmpty()?"empty":name)+" → "+(next.isEmpty()?"none":next));
            lastType=name;
            if(!rat.equals(next)){
                ModuleLog.event("Stacked network type",name+" → "+(next.isEmpty()?"none":next));
                rat=next;
                ui.removeCallbacks(updateMobile);ui.post(updateMobile);
            }
        }catch(Throwable error){ModuleLog.error("Network type model",error);
            DisplayHistory.network.add("Failed to read stacked model");
            lastType=error.getClass().getSimpleName();
            if(!rat.isEmpty()){rat="";ui.post(updateMobile);}
        }
    }
    private void setupArrows(ClassLoader cl)throws Exception{
        Class<?> model=Match.owner(cl,"com.oplus.systemui.statusbar.pipeline.ui.viewmodel.OplusStackedMobileIconViewModelImpl");
        // The ROM uses resource 0 for the "no activity painter" branch.
        hook(Match.instance(model,true,"getActivityIndicatorIconResId",int.class)).intercept(chain->{
            arrowsSeen=true;
            Object result=chain.proceed();
            boolean blank=arrows;
            if(arrowState!=null)try{blank=Boolean.TRUE.equals(readState.invoke(arrowState));}catch(Throwable ignored){ModuleLog.error("Reading data arrows",ignored);}
            if(blank)return Integer.valueOf(0);
            return result;
        });
    }
    private void onUnlock(){
        for(ViewGroup host:mobileViews){
            Gap gap=gapOf(host);
            if(gap!=null)gap.entering=0;
        }
        updateMobiles();
    }
    private void updateMobiles(){
        plain.settings(hide,arrows,large,cell,wifi,ratWeight);
        try{if(roamState!=null)writeState.invoke(roamState,Boolean.valueOf(hide));}catch(Throwable ignored){ModuleLog.error("Updating roaming state",ignored);}
        try{if(state!=null)writeState.invoke(state,Boolean.valueOf(hide||showLarge()));}catch(Throwable ignored){ModuleLog.error("Updating network type state",ignored);}
        for(ViewGroup host:new ArrayList<>(mobileViews)){
            if(host!=null)try{applySpace(host);host.postInvalidateOnAnimation();}catch(Throwable ignored){ModuleLog.error("Signal refresh",ignored);}
        }
    }
    private View compose(ViewGroup host){
        if(composeId==0)composeId=host.getResources().getIdentifier("compose_view","id",PKG);
        return composeId==0?null:host.findViewById(composeId);
    }
    private void applySpace(ViewGroup host){
        Gap gap=gapOf(host);
        if(gap!=null&&gap.managed){
            host.requestLayout();
            return;
        }
        View content=compose(host);
        if(content==null||content.getParent()!=host||!(content.getLayoutParams() instanceof FrameLayout.LayoutParams))return;
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)content.getLayoutParams();
        int base=originalMargins.computeIfAbsent(content,k->lp.getMarginEnd());
        float d=host.getResources().getDisplayMetrics().density;
        // Keep the intrinsic width of the signal drawable. The host measures the
        // label or the inter-icon gap as part of its own slot before positioning.
        int reserve=largeOnRow(host)?tuning.labelWidth(rat,d):
            (wifi||wifiOnRow.contains(host))&&wifiHook&&wifiLayout?Math.round(1.5f*d):0;
        if(lp.getMarginEnd()!=base+reserve){
            lp.setMarginEnd(base+reserve);
            content.setLayoutParams(lp);
        }
    }
    // Anchor to the nested Wi-Fi glyph, not the animated outer slot. The
    // view can stay on screen even after Android changes its default network.
    private final class Gap implements ViewTreeObserver.OnPreDrawListener,View.OnAttachStateChangeListener {
        final DisplayHistory.Track pre;
        final ViewGroup host;
        final View content;
        View peer;
        ImageView glyph;
        float applied,alignedEnd=Float.NaN;
        boolean unclipped;
        final RectF bounds=new RectF();
        boolean managed,measuredWifi,transfer,labelShown,beforeFade;
        int wifiWidth,reserved;
        long waitUntil,entering;
        final Runnable remeasure;
        final Protection.Layout changes=new Protection.Layout();
        Gap(ViewGroup host,View content){
            pre=new DisplayHistory.Track("Stacked pre-draw",host);
            this.host=host;this.content=content;gaps.put(host,new WeakReference<>(this));
            remeasure=host::requestLayout;
            host.addOnAttachStateChangeListener(this);
            if(host.isAttachedToWindow())onViewAttachedToWindow(host);
        }
        @Override public void onViewAttachedToWindow(View v){
            host.getViewTreeObserver().addOnPreDrawListener(this);
            host.post(updateMobile);
        }
        @Override public void onViewDetachedFromWindow(View v){
            ViewTreeObserver tree=host.getViewTreeObserver();
            if(tree.isAlive())tree.removeOnPreDrawListener(this);
            clearMeasure();shift(0);peer=null;glyph=null;wifiOnRow.remove(host);compact.remove(host);
            pre.record("Host detached",rat,0,0,0);
            stackedDraws.remove(host);
        }
        void clearMeasure(){
            managed=measuredWifi=transfer=labelShown=beforeFade=false;
            alignedEnd=Float.NaN;
            entering=waitUntil=0;reserved=wifiWidth=0;
            host.removeCallbacks(remeasure);
        }
        int sharedWidth(){
            float d=host.getResources().getDisplayMetrics().density;
            int width=Protocol.sharedWidth(wifiWidth,d);
            return tuning.labelSlot(rat.length()==3?Math.max(width,Protocol.labelWidth(rat,d)):width,d);
        }
        boolean waiting(){return waitUntil>SystemClock.uptimeMillis();}
        void measure(View wifiSlot){
            if(Protection.Feature.GAP.paused())return;
            if(content.getParent()!=host||!(content.getLayoutParams() instanceof FrameLayout.LayoutParams lp))return;
            float d=host.getResources().getDisplayMetrics().density;
            boolean present=wifiSlot!=null;
            boolean changed=managed&&measuredWifi!=present;
            if(present){
                int w=wifiSlot.getWidth()+wifiSlot.getPaddingStart()+wifiSlot.getPaddingEnd();
                if(w>0)wifiWidth=w;
            }
            // Only bridge callback ordering. Never draw a RAT until cellular
            // service is actually reported. One timeout, no per-frame layouts.
            long now=SystemClock.uptimeMillis();
            if(present||!large||rat.isEmpty()||showLarge()||!host.isShown())waitUntil=0;
            else if(changed){
                int data=android.provider.Settings.Global.getInt(host.getContext().getContentResolver(),"mobile_data",0);
                if(data==1)waitUntil=now+1100;
            }else if(waitUntil==0&&wifi&&reserved>0&&!compact.contains(host)){
                waitUntil=now+250;
            }
            if(now>=waitUntil)waitUntil=0;
            host.removeCallbacks(remeasure);
            if(waitUntil>0)host.postDelayed(remeasure,waitUntil-now+1);
            int next=Protocol.allocation(present,showLarge(),waitUntil>0,compact.contains(host),sharedWidth(),d);
            if(changed||next!=reserved)ModuleLog.event("Network handover spacing","Wi-Fi="+present+" reserved="+next+" waiting="+(waitUntil>0));
            // Only the single layout that exchanges two occupied slots needs
            // to discard the stale X origin; all other ROM motion is untouched.
            if(changed){
                transfer=next>0&&reserved>0&&!compact.contains(host);
                beforeFade=present&&transfer;
                // Start at Wi-Fi departure, never at window visibility changes.
                entering=!present&&transfer&&host.isShown()&&android.animation.ValueAnimator.areAnimatorsEnabled()?now:0;
            }
            measuredWifi=present;managed=true;reserved=next;
            int base=originalMargins.computeIfAbsent(content,k->lp.getMarginEnd());
            if(lp.getMarginEnd()!=base+next){
                changes.changed(Protection.Feature.GAP);
                lp.setMarginEnd(base+next);
                lp.resolveLayoutDirection(host.getLayoutDirection());
                content.forceLayout();host.forceLayout();
            }
        }
        void shift(float next){
            if(applied==next)return;
            boolean outside=next<0||content.getRight()+next>host.getWidth();
            if(outside&&host.getClipChildren()){host.setClipChildren(false);unclipped=true;}
            if(!outside&&unclipped){host.setClipChildren(true);unclipped=false;}
            content.setTranslationX(content.getTranslationX()-applied+next);
            applied=next;
        }
        // The control center can replay the whole strip while its source
        // window is hidden. Only visibility *within* this strip changes the
        // distance from the preceding status icon to the signal bars.
        boolean visibleInRow(View v){
            ViewParent row=host.getParent();
            if(row==null||!v.isAttachedToWindow())return false;
            while(v.getVisibility()==View.VISIBLE){
                ViewParent parent=v.getParent();
                if(parent==row)return true;
                if(!(parent instanceof View next))return false;
                v=next;
            }
            return false;
        }
        boolean findGlyph()throws Exception{
            if(!wifiLayout||signalId==0||host.getLayoutDirection()!=View.LAYOUT_DIRECTION_LTR)return false;
            if(peer==null||peer.getParent()!=host.getParent()||glyph==null||!visibleInRow(glyph)){
                peer=null;glyph=null;
                for(View v:wifiViews)if(v!=null&&v.getParent()==host.getParent()
                    &&v.findViewById(signalId) instanceof ImageView img&&visibleInRow(img)){
                    peer=v;glyph=img;break;
                }
            }
            return peer!=null&&glyph.getWidth()>0&&glyph.getDrawable()!=null
                &&((Integer)visibleState.invoke(peer))==0;
        }
        float correction()throws Exception{
            boolean present=findGlyph()&&(!managed||measuredWifi);
            if(present?wifiOnRow.add(host):wifiOnRow.remove(host))host.post(updateMobile);
            if(content.getParent()!=host||!visibleInRow(content)
                    ||((Integer)mobileVisible.invoke(host))!=0)return 0;
            // ColorOS lays out the Wi-Fi slot before the alpha animation. Its
            // spacer can change during this delay. Keep the last row-relative
            // anchor until the native glyph is actually visible.
            if(beforeFade&&measuredWifi&&!compact.contains(host)&&(!present||peer.getAlpha()==0)){
                if(host.getParent() instanceof View p&&Float.isFinite(alignedEnd))
                    return Protocol.beforeWifiFade(alignedEnd,rowEnd(p),host.getResources().getDisplayMetrics().density);
            }
            if(!present)return 0;
            if(peer.getAlpha()>0)beforeFade=false;
            bounds.set(glyph.getDrawable().getBounds());
            if(bounds.isEmpty())return 0;
            glyph.getImageMatrix().mapRect(bounds);
            float left=glyph.getPaddingLeft()+bounds.left;
            for(View v=glyph;v!=peer;){
                if(!(v.getParent() instanceof View p))return 0;
                left+=v.getX()-p.getScrollX();v=p;
            }
            left+=peer.getX()+(Float)wifiOffset.invoke(peer);
            float right=host.getX()+(Float)mobileOffset.invoke(host)+content.getX()-applied
                +content.getWidth()-content.getPaddingRight();
            float delta=Protocol.signalShift(left-right,host.getResources().getDisplayMetrics().density);
            maxCorrection=Math.max(maxCorrection,Math.round(Math.abs(delta)));
            return delta;
        }
        float rowEnd(View parent)throws Exception{
            return parent.getWidth()-host.getX()-(Float)mobileOffset.invoke(host)-content.getLeft();
        }
        @Override public boolean onPreDraw(){
            try{
                if(Protection.Feature.GAP.paused()){
                    host.getViewTreeObserver().removeOnPreDrawListener(this);
                    clearMeasure();
                    shift(0);
                    wifiOnRow.remove(host);
                    applySpace(host);
                    return true;
                }
                shift(correction());
                if(!beforeFade&&managed&&reserved>0&&!compact.contains(host)&&host.isShown()
                    &&((Integer)mobileVisible.invoke(host))==0&&host.getParent() instanceof View p)
                    alignedEnd=rowEnd(p)-applied;
                String reason=rowBlock(host);
                if(reason==null&&managed)reason=measuredWifi?"Wi-Fi occupies the slot":reserved<=0?"No space reserved":null;
                if(reason==null)reason=!host.isShown()?"Host hidden":!content.isShown()?"Content hidden":
                    ((Integer)mobileVisible.invoke(host))!=0?"System hid the signal icon":null;
                boolean draw=reason==null;
                if(pre.record(draw?(host.getAlpha()==0?"Ready, host transparent":"Ready"):reason,rat,host.getWidth()-content.getRight(),0,managed?reserved:-1)){
                    DisplayHistory.Track trace=stackedDraws.get(host);
                    if(trace!=null)trace.reset();
                }
                if(draw!=labelShown){
                    labelShown=draw;
                    ModuleLog.event("Stacked large label","pre-draw ready="+draw+" reserved="+reserved+" network type="+rat);
                    if(!host.isShown()||!content.isShown())entering=0;
                    host.invalidate();
                }
            }catch(Throwable ignored){
                Protection.Feature.GAP.error("Signal spacing",ignored);
                try{shift(0);}catch(RuntimeException e){ModuleLog.error("Restoring spacing",e);}
                entering=0;
            }
            return true;
        }
        float opacity(){
            if(entering==0)return 1;
            float a=Protocol.ease(SystemClock.uptimeMillis()-entering,150);
            if(a>=1)entering=0;
            else host.postInvalidateOnAnimation();
            return a;
        }
    }
    private void setupHandover(ClassLoader cl)throws Exception{
        Class<?> row=Class.forName(PKG+".statusbar.phone.StatusIconContainer",false,cl).asSubclass(ViewGroup.class);
        Class<?> state=Class.forName(row.getName()+"$StatusIconState",false,cl);
        Class<?> icon=Class.forName(PKG+".statusbar.StatusIconDisplayable",false,cl);
        Class<?> wifiType=Match.owner(cl,"com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarWifiView");
        Method visible=icon.getMethod("isIconVisible"),blocked=icon.getMethod("isIconBlocked");
        Method x=state.getMethod("getXTranslation");
        java.lang.reflect.Field distance=state.getDeclaredField("distanceToViewEnd");
        if(distance.getType()!=float.class||x.getReturnType()!=float.class)throw new NoSuchFieldException("slot distance");
        distance.setAccessible(true);
        Method measure=Match.instance(row,true,"onMeasure",void.class,int.class,int.class);
        Method apply=Match.instance(state,true,"applyToView",void.class,View.class);
        hook(apply).intercept(chain->{
            if(Protection.Feature.GAP.paused())return chain.proceed();
            try{
                if(chain.getArg(0) instanceof ViewGroup host&&host.getParent() instanceof ViewGroup parent){
                    Gap g=gapOf(host);
                    if(g!=null&&g.managed&&g.transfer
                            &&host.getLayoutDirection()==View.LAYOUT_DIRECTION_LTR){
                        g.transfer=false;
                        Object s=chain.getThisObject();
                        float end=parent.getWidth()-(Float)x.invoke(s)-host.getWidth();
                        if(end>=0&&Float.isFinite(end))distance.setFloat(s,end);
                    }
                }
            }catch(Throwable ignored){Protection.Feature.GAP.error("Network handover layout",ignored);}
            return chain.proceed();
        });
        hook(measure).intercept(chain->{
            if(Protection.Feature.GAP.paused())return chain.proceed();
            ViewGroup parent=(ViewGroup)chain.getThisObject();
            Gap g=null;
            try{
                View active=null;
                for(int i=0;i<parent.getChildCount();i++){
                    View v=parent.getChildAt(i);
                    if(wifiType.isInstance(v)&&Boolean.TRUE.equals(visible.invoke(v))&&!Boolean.TRUE.equals(blocked.invoke(v)))active=v;
                    if(g==null&&v instanceof ViewGroup h)g=gapOf(h);
                }
                if(g!=null)g.measure(active);
            }catch(Throwable ignored){Protection.Feature.GAP.error("Network handover measurement",ignored);if(g!=null)g.clearMeasure();}
            return chain.proceed();
        });
    }
    private void setCompact(ViewGroup host,boolean next){
        if(!(next?compact.add(host):compact.remove(host)))return;
        if(next)compactions++;
        ModuleLog.event("Stacked spacing for Live Alerts","narrowed="+next);
        // Never mutate a child's LayoutParams inside StatusIconContainer.onLayout.
        host.post(()->{
            if(host.isAttachedToWindow())try{applySpace(host);host.invalidate();}catch(Throwable ignored){ModuleLog.error("Restoring row width",ignored);}
        });
    }
    private interface CloudSpan {
        Object locate(View view,boolean scale)throws ReflectiveOperationException;
    }
    private static CloudSpan cloudSpan(Class<?> calculator,Class<?> pair)throws ReflectiveOperationException{
        try{
            Method span=calculator.getMethod("computeSeedlingHiddenLocation",View.class,boolean.class);
            if(!Modifier.isStatic(span.getModifiers())||span.getReturnType()!=pair)
                throw new NoSuchMethodException("cloud geometry");
            return (view,scale)->span.invoke(null,view,scale);
        }catch(NoSuchMethodException legacy){
            // ColorOS 16 performs these two branches inside calculateIconTranslations.
            Method find=calculator.getMethod("getScaledAncestorViewOrNull",View.class);
            Class<?> ancestor=find.getReturnType();
            Method fraction=ancestor.getMethod("getScaleFraction",boolean.class);
            Method group=ancestor.getMethod("getScaledAncestorView");
            Method pivot=ancestor.getMethod("getPivotXDirection");
            Method scaled=calculator.getMethod("getLocationByScaledAncestorView",View.class,ViewGroup.class,
                float.class,pivot.getReturnType());
            Method normal=calculator.getMethod("getLocationByDefault",View.class);
            if(fraction.getReturnType()!=float.class||group.getReturnType()!=ViewGroup.class||
                normal.getReturnType()!=pair||scaled.getReturnType()!=pair||!Modifier.isStatic(find.getModifiers())||
                !Modifier.isStatic(normal.getModifiers())||!Modifier.isStatic(scaled.getModifiers()))throw legacy;
            return (view,scale)->{
                Object parent=find.invoke(null,view);
                if(parent==null)return normal.invoke(null,view);
                return scaled.invoke(null,view,group.invoke(parent),fraction.invoke(parent,scale),pivot.invoke(parent));
            };
        }
    }
    private void setupCloud(ClassLoader cl)throws Exception{
        String pkg="com.oplus.systemui.statusbar.seeding.";
        Class<?> owner=Class.forName(pkg+"OplusSeedlingCardController",false,cl);
        Class<?> location=Class.forName(PKG+".statusbar.phone.StatusBarLocation",false,cl);
        Class<?> row=Class.forName(PKG+".statusbar.phone.StatusIconContainer",false,cl).asSubclass(ViewGroup.class);
        Method calculate=Match.instance(owner,true,"calculateIconTranslations",void.class,location,row,boolean.class);
        java.lang.reflect.Field dispatcher=owner.getDeclaredField("hiddenIconDispatcher");
        dispatcher.setAccessible(true);
        Class<?> iface=dispatcher.getType();
        Method areas=iface.getMethod("getHiddenAreas",location);
        Method scale=iface.getMethod("getLastShouldScale",location);
        Class<?> pairType=Class.forName("kotlin.Pair",false,cl);
        CloudSpan span=cloudSpan(Class.forName(pkg+"ILocationCalculatorKt",false,cl),pairType);
        Method first=pairType.getMethod("getFirst"),second=pairType.getMethod("getSecond");
        Method x=Class.forName(PKG+".statusbar.notification.stack.ViewState",false,cl).getMethod("getXTranslation");
        if(scale.getReturnType()!=boolean.class||x.getReturnType()!=float.class||
                !List.class.isAssignableFrom(areas.getReturnType()))throw new NoSuchMethodException("cloud geometry");
        hook(calculate).intercept(chain->{
            Object result=chain.proceed();
            ViewGroup container=(ViewGroup)chain.getArg(1);
            if(container==null)return result;
            TextView clock=clockIcons.cloudClock(container);
            if(clock!=null){
                List<?> hidden=null;
                int left=0,right=0;
                try{
                    Object dispatch=dispatcher.get(chain.getThisObject()),where=chain.getArg(0);
                    hidden=(List<?>)areas.invoke(dispatch,where);
                    if(hidden!=null&&!hidden.isEmpty()){
                        Object pair=span.locate(clock,(boolean)scale.invoke(dispatch,where));
                        left=((Number)first.invoke(pair)).intValue();
                        right=((Number)second.invoke(pair)).intValue();
                    }
                }catch(ReflectiveOperationException|RuntimeException ignored){ModuleLog.error("Clock spacing for Live Alerts",ignored);/* Restore on unsupported ROMs. */}
                clockIcons.avoidCloud(container,clock,hidden,left,right);
                if(statusReturn!=null&&statusReturn.enabled())statusReturn.cloud(clock,hidden,left,right);
            }
            for(int i=0;i<container.getChildCount();i++){
                if(!(container.getChildAt(i) instanceof ViewGroup host))continue;
                PlainMobile.Row single=plain.row(host);
                if(single==null&&!mobileViews.contains(host))continue;
                boolean small=false;
                try{
                    Gap g=gapOf(host);
                    boolean shared=g!=null&&g.managed;
                    if(container.getLayoutDirection()!=View.LAYOUT_DIRECTION_LTR)continue;
                    if(single!=null){
                        if(single.label.isEmpty())continue;
                    }else if(shared?(g.measuredWifi||(!showLarge()&&!g.waiting())):(!showLarge()||wifiOnRow.contains(host)))continue;
                    Object dispatch=dispatcher.get(chain.getThisObject()),where=chain.getArg(0);
                    List<?> hidden=(List<?>)areas.invoke(dispatch,where);
                    if(hidden==null||hidden.isEmpty())continue;
                    int extra;
                    if(single!=null)extra=single.reserved;
                    else{
                        View content=compose(host);
                        Integer base=originalMargins.get(content);
                        if(base==null||!(content.getLayoutParams() instanceof FrameLayout.LayoutParams lp))continue;
                        extra=Math.max(0,lp.getMarginEnd()-base);
                    }
                    int tag=host.getResources().getIdentifier("status_bar_view_state_tag","id",PKG);
                    Object target=tag==0?null:host.getTag(tag);
                    if(target==null)continue;
                    Object pair=span.locate(container,(boolean)scale.invoke(dispatch,where));
                    int start=((Number)first.invoke(pair)).intValue(),end=((Number)second.invoke(pair)).intValue();
                    float factor=(end-start)/(float)container.getWidth();
                    if(!(factor>0&&factor<=2))continue;
                    // Use the ROM's target, not a transient animated translation.
                    float d=host.getResources().getDisplayMetrics().density;
                    float shift=icons.labelOffset(container,d);
                    int right=start+Math.round(((Float)x.invoke(target)+host.getWidth()-shift)*factor);
                    float scaled=factor*tuning.scale(Tuning.Option.SIGNAL);
                    int nativeWidth=Math.round((host.getWidth()-extra)*scaled);
                    int labelWidth=shared?g.sharedWidth():tuning.labelWidth(single==null?rat:single.label,d);
                    int fullLabel=Math.round(labelWidth*scaled);
                    boolean wasCompact=single==null?compact.contains(host):single.compact;
                    for(Object area:hidden)if(area instanceof Rect r&&!r.isEmpty()&&
                            Protocol.cloudOverlap(right,nativeWidth,fullLabel,r.left,r.right,wasCompact?Math.round(d):0)){
                        small=true;break;
                    }
                }catch(Throwable ignored){ModuleLog.error("Signal spacing for Live Alerts",ignored);/* Fall back to native visibility on ROM changes. */}
                finally{
                    if(single==null)setCompact(host,small);
                    else if(single.compact!=small){
                        single.compact=small;
                        ModuleLog.event("Single-row spacing for Live Alerts","narrowed="+small);
                        if(small)compactions++;
                        host.postInvalidateOnAnimation();
                    }
                }
            }
            return result;
        });
    }
    private void setupMobile(ClassLoader cl)throws Exception{
        Class<?> type=Match.owner(cl,"com.oplus.systemui.statusbar.pipeline.shared.ui.view.OplusSingleBindableStatusBarComposeIconView").asSubclass(ViewGroup.class);
        mobileSlot=Match.instance(type,false,"getSlot",String.class);
        mobileVisible=Match.instance(type,false,"getVisibleState",int.class);
        try{mobileTint=Match.instance(type,false,"getLastAppliedTint",int.class);}catch(Exception ignored){ModuleLog.error("Signal tint interface",ignored);}
        try{mobileOffset=Match.instance(type,false,"getTransXForCoord",float.class);}catch(Exception ignored){ModuleLog.error("Signal offset interface",ignored);}
        Method draw=Match.instance(type,true,"dispatchDraw",void.class,Canvas.class);
        try{
            hook(Match.instance(type,true,"dump",void.class,java.io.PrintWriter.class,String[].class)).intercept(chain->{
                Object result=chain.proceed();
                try{
                    java.io.PrintWriter out=(java.io.PrintWriter)chain.getArg(0);
                    Gap g=gapOf((ViewGroup)chain.getThisObject());
                    out.println("      "+TAG+" wifi="+wifi+" features="+features()+" hide="+hide+" cell="+cell+" vpn="+vpn+" merge="+merge+" large="+large+
                        " arrows="+arrows+" rat="+rat+" model="+lastType+" show="+showLarge()+
                        " slot="+(g==null?"none":g.managed+"/"+g.measuredWifi+"/"+g.wifiWidth+"/"+g.reserved+"/"+g.applied)+
                        " security="+watch.usingController+" gapFixPx="+maxCorrection+
                        " layout="+mobileLayout+"/"+wifiLayout+" text="+textSeen.get()+" arrowsSeen="+arrowsSeen);
                }catch(Throwable ignored){}
                return result;
            });
        }catch(Throwable ignored){}
        hook(draw).intercept(chain->{
            Object result=chain.proceed();
            try{
                ViewGroup host=(ViewGroup)chain.getThisObject();
                if(!"stacked_mobile".equals(mobileSlot.invoke(host)))return result;
                watch.start(host.getContext());
                DisplayHistory.Track trace=stackedDraws.computeIfAbsent(host,h->new DisplayHistory.Track("Stacked draw",h));
                View content=compose(host);
                if(content==null||content.getParent()!=host||!(content.getLayoutParams() instanceof FrameLayout.LayoutParams)){
                    trace.record("Incompatible content layout",rat,0,0,0);
                    mobileMismatch=!mobileLayout;return result;
                }
                mobileLayout=true;mobileMismatch=false;
                if(mobileViews.add(host)){
                    host.post(updateMobile);
                    if(mobileOffset!=null&&wifiOffset!=null&&wifiHook)new Gap(host,content);
                }
                String reason=rowBlock(host);
                if(reason==null)reason=((Integer)mobileVisible.invoke(host))!=0?"System hid the signal icon":!content.isShown()?"Content hidden":null;
                Gap g=gapOf(host);
                int reserved=g!=null&&g.managed?g.reserved:-1;
                if(reason==null&&g!=null&&g.managed)reason=g.measuredWifi?"Wi-Fi occupies the slot":g.reserved==0?"No space reserved":null;
                if(reason!=null){
                    trace.record(reason,rat,host.getWidth()-content.getRight(),0,reserved);
                    return result;
                }
                float d=host.getResources().getDisplayMetrics().density;
                float start=content.getRight();
                float available=host.getWidth()-start;
                int inset=tuning.labelInset(d);
                start+=inset;available-=inset;
                float minimum=(4.1f+12*tuning.labelScale())*d;
                int need=(int)Math.ceil(minimum);
                if(available<minimum){
                    trace.record("Insufficient width",rat,(int)available,need,reserved);
                    return result;
                }
                if(labelPaint==null)labelPaint=new KeyMark.Generation();
                int color=tint(host,null);
                int originalAlpha=Color.alpha(color);
                if(g!=null)color=(color&0xffffff)|(Math.round(originalAlpha*g.opacity())<<24);
                Canvas canvas=(Canvas)chain.getArg(0);
                String label=rat;
                boolean submitted=labelPaint.drawFitted(canvas,label,start,available,host.getHeight()*.5f,d,color,tuning.labelScale(),
                    fonts.face(host,Protocol.AppleFont.RAT,ratWeight));
                if(submitted&&originalAlpha>0&&Color.alpha(color)==0)
                    trace.record("Submitted, transparent at start of fade-in",label,(int)available,need,reserved);
                else trace.drawn(submitted,canvas,host,start,available,color,label,(int)available,need,reserved);
            }catch(Throwable ignored){Protection.Feature.STACKED.error("Stacked draw",ignored);}
            return result;
        });
    }
    private void setupSecurity(ClassLoader cl)throws Exception{
        Class<?> controller=Class.forName(PKG+".statusbar.policy.SecurityControllerImpl",false,cl);
        Method enabled=Match.instance(controller,true,"isVpnEnabled",boolean.class);
        enabled.setAccessible(true);
        hook(Match.instance(controller,true,"fireCallbacks",void.class)).intercept(chain->{
            Object result=chain.proceed();
            try{
                Object owner=chain.getThisObject();
                watch.securityChanged(()->(Boolean)enabled.invoke(owner));
            }catch(Throwable ignored){ModuleLog.error("VPN callback",ignored);}
            return result;
        });
    }
    private boolean isVpn(View icon){
        try{
            if(!"vpn".equals(getSlot.invoke(icon)))return false;
            vpnViews.add(icon);
            return true;
        }catch(Throwable ignored){Protection.Feature.VPN.error("VPN slot",ignored);return false;}
    }
    private void setupVpn(ClassLoader cl)throws Exception{
        Class<?> icon=Class.forName(PKG+".statusbar.StatusBarIconView",false,cl);
        icon.asSubclass(View.class);
        getSlot=Match.instance(icon,false,"getSlot",String.class);
        Method visible=Match.instance(icon,true,"isIconVisible",boolean.class);
        Class<?> stat=Match.owner(cl,"com.oplus.systemui.statusbar.widget.StatIconView").asSubclass(icon);
        Method draw=Match.instance(stat,true,"onDraw",void.class,Canvas.class);
        // Both interceptors remain inert unless the pair installed successfully.
        hook(visible).intercept(chain->{
            Object result=chain.proceed();
            if(Boolean.TRUE.equals(result)&&!Protection.Feature.VPN.paused()&&isVpn((View)chain.getThisObject())&&merging())return Boolean.FALSE;
            return result;
        });
        hook(draw).intercept(chain->{
            if(merging() && isVpn((View)chain.getThisObject())) return null;
            return chain.proceed();
        });
        Log.i(TAG,"VPN slot ready");
    }
    private int tint(ViewGroup host,ImageView img){
        if(decorColor!=null)try{
            for(int i=0;i<host.getChildCount();i++){
                View dot=host.getChildAt(i);
                if(!iconType.isInstance(dot))continue;
                int color=decorColor.getInt(dot);
                if(Color.alpha(color)!=0)return color;
            }
        }catch(Throwable ignored){ModuleLog.error("Decor color",ignored);}
        Method tintMethod=img==null?mobileTint:appliedTint;
        if(tintMethod!=null)try{
            int actual=(Integer)tintMethod.invoke(host);
            if(Color.alpha(actual)>0)return actual;
        }catch(Throwable ignored){ModuleLog.error("Icon tint",ignored);}
        if(img==null)return Color.WHITE;
        ColorStateList t=img.getImageTintList();
        if(t!=null)return t.getColorForState(img.getDrawableState(),t.getDefaultColor());
        ColorFilter f=img.getColorFilter();
        if(f instanceof PorterDuffColorFilter)try{return (Integer)f.getClass().getMethod("getColor").invoke(f);}catch(Throwable ignored){ModuleLog.error("Color filter",ignored);}
        if(f instanceof BlendModeColorFilter)return ((BlendModeColorFilter)f).getColor();
        if(img.getDrawable()!=null){
            f=img.getDrawable().getColorFilter();
            if(f instanceof PorterDuffColorFilter)try{return (Integer)f.getClass().getMethod("getColor").invoke(f);}catch(Throwable ignored){ModuleLog.error("Color filter fallback",ignored);}
            if(f instanceof BlendModeColorFilter)return ((BlendModeColorFilter)f).getColor();
        }
        return Color.WHITE;
    }
    private final class Corner extends android.graphics.drawable.Drawable {
        private final ViewGroup host;
        private final ImageView img;
        Corner(ViewGroup host,ImageView img){this.host=host;this.img=img;}
        @Override public void draw(Canvas canvas){
            try{
                if(!merging()||!wifi||!vpn||!img.isShown()||img.getDrawable()==null||((Integer)visibleState.invoke(host))!=0)return;
                float d=Math.min(img.getResources().getDisplayMetrics().density,Math.min(img.getWidth()/19f,img.getHeight()/14f));
                // Keep the rotated teeth inside the Wi-Fi ImageView's clipping bounds.
                if(d>0)badge.draw(canvas,img.getWidth()-4.1f*d,img.getHeight()-4.8f*d,d,tint(host,img));
            }catch(Throwable ignored){Protection.Feature.VPN.error("VPN badge",ignored);}
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private void attach(ViewGroup host){
        wifiViews.add(host);
        if(wifiSeen.compareAndSet(false,true)) Log.i(TAG,"Wi-Fi view reached");
        watch.start(host.getContext());
        if(signalId==0)signalId=host.getResources().getIdentifier("wifi_signal","id",PKG);
        View child=signalId==0?null:host.findViewById(signalId);
        if(!(child instanceof ImageView)){wifiMismatch=!wifiLayout;return;}
        if(child.getWidth()==0)return;
        if(!wifiLayout){
            wifiLayout=true;wifiMismatch=false;
            ui.post(()->{refreshVpn();updateMobiles();});
        }
        WeakReference<Corner> ref=signals.get(host);
        Corner old=ref==null?null:ref.get();
        boolean wanted=merging()&&wifi&&vpn;
        if(old!=null&&(!wanted||old.img!=child)){
            ModuleLog.event("VPN badge","Removed");
            old.img.getOverlay().remove(old);
            old.img.invalidate();
            signals.remove(host);
            old=null;
        }
        if(!wanted)return;
        ImageView img=(ImageView)child;
        if(old!=null&&old.getCallback()!=null){
            old.setBounds(0,0,img.getWidth(),img.getHeight());
            return;
        }
        Corner mark=new Corner(host,img);
        mark.setBounds(0,0,img.getWidth(),img.getHeight());
        ModuleLog.event("VPN badge","Attached");
        img.getOverlay().add(mark);
        signals.put(host,new WeakReference<>(mark));
        img.postInvalidateOnAnimation();
    }
    private void setupWifi(ClassLoader cl)throws Exception{
        Class<?> type=Match.owner(cl,"com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarWifiView").asSubclass(ViewGroup.class);
        visibleState=Match.instance(type,false,"getVisibleState",int.class);
        Method draw=Match.instance(type,true,"dispatchDraw",void.class,Canvas.class);
        try{wifiOffset=Match.instance(type,false,"getTransXForCoord",float.class);}catch(Throwable ignored){ModuleLog.error("Wi-Fi offset interface",ignored);}
        try{appliedTint=Match.instance(type,false,"getLastAppliedTint",int.class);}
        catch(NoSuchMethodException legacy){hooks.put("Wi-Fi color source","System icon tint");}
        try{
            iconType=Class.forName(PKG+".statusbar.StatusBarIconView",false,cl);
            decorColor=iconType.getDeclaredField("mDecorColor");
            decorColor.setAccessible(true);
            hook(Match.instance(iconType.asSubclass(View.class),true,"setDecorColor",void.class,int.class)).intercept(chain->{
                Object result=chain.proceed();
                ViewParent parent=((View)chain.getThisObject()).getParent();
                if(type.isInstance(parent))invalidateSignal((View)parent);
                else if(parent instanceof ViewGroup&&mobileViews.contains(parent))((View)parent).postInvalidateOnAnimation();
                return result;
            });
        }catch(Throwable e){warn("Wireless status",e);}
        try{
            Class<?> base=Class.forName(PKG+".statusbar.pipeline.shared.ui.view.ModernStatusBarView",false,cl);
            for(Method method:base.getDeclaredMethods()){
                if(!method.getName().equals("onDarkChangedWithContrast")||Modifier.isStatic(method.getModifiers())
                        ||method.getReturnType()!=void.class||!Arrays.equals(method.getParameterTypes(),new Class<?>[]{ArrayList.class,int.class,int.class}))continue;
                hook(method).intercept(chain->{
                    Object result=chain.proceed();
                    if(type.isInstance(chain.getThisObject()))invalidateSignal((View)chain.getThisObject());
                    return result;
                });
            }
        }catch(Throwable e){warn("Wi-Fi icon",e);}
        hook(draw).intercept(chain->{
            try{attach((ViewGroup)chain.getThisObject());}catch(Throwable ignored){ModuleLog.error("Wi-Fi layout",ignored);}
            return chain.proceed();
        });
        Log.i(TAG,"Wi-Fi corner ready");
    }
    private void setupClock(ClassLoader cl)throws Exception{
        Class<?> type=Class.forName(PKG+".statusbar.policy.Clock",false,cl).asSubclass(TextView.class);
        hook(type.getDeclaredConstructor(Context.class,android.util.AttributeSet.class,int.class)).intercept(chain->{
            Object result=chain.proceed();
            try{clocks.watch((TextView)chain.getThisObject());}catch(Throwable e){warn("Clock attachment",e);}
            return result;
        });
        hook(Match.instance(type,true,"getSmallTime",CharSequence.class)).intercept(chain->{
            Object result=chain.proceed();
            try{clocks.apply((TextView)chain.getThisObject());}catch(Throwable e){warn("Clock refresh",e);}
            return result;
        });
    }
    private void setupIcons(ClassLoader cl)throws Exception{
        Class<?> row=Class.forName(PKG+".statusbar.phone.StatusIconContainer",false,cl).asSubclass(ViewGroup.class);
        icons.resolve(cl);
        hook(Match.instance(row,true,"onLayout",void.class,boolean.class,int.class,int.class,int.class,int.class)).intercept(chain->{
            Object result=chain.proceed();
            try{icons.observe((ViewGroup)chain.getThisObject());}catch(Throwable e){warn("Icon container",e);}
            return result;
        });
    }
    private void setupMirrors(ClassLoader cl)throws Exception{
        Class<?> frame=Class.forName("com.oplus.systemui.seamless.widget.StatusBarFakeFrame",false,cl)
            .asSubclass(ViewGroup.class);
        Method source=Match.instance(frame,true,"getMView",View.class);
        source.setAccessible(true);
        // Both simple and separate shades bind the real status bar before sizing the mirror.
        hook(Match.instance(frame,true,"bindRealView",void.class)).intercept(chain->{
            if(icons.enabled()||tuning.customClock())try{
                View view=(View)source.invoke(chain.getThisObject());
                if(view!=null){
                    icons.prepareMirror(view);
                    if(tuning.customClock()&&view.getId()!=View.NO_ID&&
                            view.getId()==view.getResources().getIdentifier("clock_for_fake","id",PKG)){
                        int id=view.getResources().getIdentifier("clock","id",PKG);
                        if(id!=0&&view.findViewById(id) instanceof TextView clock)clocks.apply(clock);
                    }
                }
            }catch(Throwable e){warn("Notification shade mirror",e);}
            return chain.proceed();
        });
        // Unlike the two side containers, the dynamic group is itself the mirror
        // source. Its direct draw(Canvas) skips the matrix normally applied by its parent.
        hook(Match.instance(frame,true,"dispatchDraw",void.class,Canvas.class)).intercept(chain->{
            if(Protection.Feature.ICONS.paused()||tuning.iconsX()==0&&tuning.iconsY()==0)return chain.proceed();
            Canvas canvas=(Canvas)chain.getArg(0);
            int saved=0;
            try{
                if(source.invoke(chain.getThisObject()) instanceof View view){
                    Matrix shift=icons.dynamicMirror(view);
                    if(shift!=null){saved=canvas.save();canvas.concat(shift);}
                }
            }catch(ReflectiveOperationException|RuntimeException e){warn("Dynamic icon mirror",e);}
            try{return chain.proceed();}
            finally{if(saved!=0)canvas.restoreToCount(saved);}
        });
    }
    private void setupClockMotion(ClassLoader cl,boolean simple)throws Exception{
        Class<?> owner=Match.owner(cl,simple?"com.oplus.systemui.separate.OplusSimpleQSFakeController":
                "com.oplus.systemui.qs.fake.OplusQSFakeStatusController");
        Method update=simple?owner.getDeclaredMethod("access$updateFakeToStatusBarTranslation",owner):
                Match.instance(owner,true,"updateElementTranslation",void.class);
        Field container=owner.getDeclaredField(simple?"fakeClockViewContainer":"fakeClockContainer");
        Field distance=owner.getDeclaredField(simple?"fakeToClockTranslationX":"clockTranslationX");
        Field vertical=simple?clockVertical(owner):null;
        if(vertical!=null){
            if(vertical.getType()!=float.class||Modifier.isStatic(vertical.getModifiers()))
                throw new NoSuchFieldException(vertical.getName());
            vertical.setAccessible(true);
        }
        if(Modifier.isStatic(update.getModifiers())!=simple||update.getReturnType()!=void.class||
                !ViewGroup.class.isAssignableFrom(container.getType())||distance.getType()!=float.class||
                Modifier.isStatic(container.getModifiers())||Modifier.isStatic(distance.getModifiers()))
            throw new NoSuchMethodException(owner.getName()+" clock motion");
        Class<?> frame=Match.owner(cl,"com.oplus.systemui.seamless.widget.StatusBarFakeFrame");
        Method source=Match.instance(frame,true,"getMView",View.class);
        source.setAccessible(true);
        container.setAccessible(true);
        distance.setAccessible(true);
        hook(update).intercept(chain->{
            Object result=chain.proceed();
            if(Protection.Feature.CLOCK.paused())return result;
            boolean left=tuning.get(Tuning.Option.LEFT)!=0;
            boolean baseline=vertical!=null&&tuning.get(Tuning.Option.SIZE)!=0;
            if(!left&&!baseline)return result;
            try{
                Object controller=simple?chain.getArg(0):chain.getThisObject();
                ViewGroup mirror=(ViewGroup)container.get(controller);
                if(mirror==null)return result;
                for(int i=0;i<mirror.getChildCount();i++){
                    View child=mirror.getChildAt(i);
                    if(!frame.isInstance(child)||!(source.invoke(child) instanceof View real))continue;
                    int id=real.getResources().getIdentifier("clock","id",PKG);
                    if(id==0||!(real.findViewById(id) instanceof TextView clock))continue;
                    // The two clocks are centered, but different text sizes put
                    // their baselines at different offsets from the center.
                    if(baseline&&clock.getBaseline()>=0&&clock.getHeight()>0&&mirror.getHeight()>0){
                        float y=clock.getBaseline()+(mirror.getHeight()-clock.getHeight())*.5f;
                        float dy=y-mirror.getPivotY();
                        if(dy!=0){
                            vertical.setFloat(controller,vertical.getFloat(controller)-dy);
                            mirror.setPivotY(y);
                        }
                    }
                    if(!left||mirror.getLayoutDirection()!=View.LAYOUT_DIRECTION_LTR)break;
                    // ColorOS just rebuilt both values from the stock start padding.
                    // Anchor the scaled digits and the crossfade to the same point.
                    float start=clock.getPaddingLeft();
                    float shift=start-mirror.getPivotX();
                    if(shift!=0){
                        distance.setFloat(controller,distance.getFloat(controller)+(simple?shift:-shift));
                        mirror.setPivotX(start);
                    }
                    break;
                }
            }catch(Throwable e){warn("Clock transition",e);}
            return result;
        });
    }
    private static Field clockVertical(Class<?> owner){
        try{return owner.getDeclaredField("fakeToClockTranslationY");}
        catch(NoSuchFieldException horizontalOnly){return null;}
    }
    private void setupControlCenterClock(ClassLoader cl)throws Exception{
        // The separate control center translates its clock without calling
        // either scale setter. Both the drag and reset pass through this method.
        Class<?> owner=Match.owner(cl,"com.oplus.systemui.plugins.qs.seamless.SeparateQSFakeStatusController");
        Method update=Match.instance(owner,true,"updateLeftAreaState",void.class,float.class);
        Field container=owner.getDeclaredField("fakeClockContainer");
        if(!ViewGroup.class.isAssignableFrom(container.getType())||Modifier.isStatic(container.getModifiers()))
            throw new NoSuchFieldException(container.toString());
        container.setAccessible(true);
        Class<?> listener=Class.forName(owner.getName()+"$qsPanelExpandFractionListener$1",false,cl);
        deoptimize(Match.instance(listener,true,"onFractionChanged",void.class,float.class));
        hook(update).intercept(chain->{
            Object result=chain.proceed();
            try{
                if(container.get(chain.getThisObject()) instanceof ViewGroup layer)
                    clockIcons.updateMirror(layer,(float)chain.getArg(0),null);
            }catch(Throwable e){warn("Control Center",e);}
            return result;
        });
    }
    private void setupClockScale(ClassLoader cl,boolean simple)throws Exception{
        Class<?> owner=Match.owner(cl,simple?"com.oplus.systemui.separate.OplusSimpleQSFakeController":
                "com.oplus.systemui.qs.fake.OplusQSFakeStatusController");
        Field container=owner.getDeclaredField(simple?"fakeClockViewContainer":"fakeClockContainer");
        Field notificationLayer=null;
        try{
            notificationLayer=owner.getDeclaredField(simple?"fakeNotificationContainer":"fakeNotificationIconContainer");
            notificationLayer.setAccessible(true);
        }catch(NoSuchFieldException ignored){ /* Fall back to clock opacity. */ }
        final Field notificationField=notificationLayer;
        Field header=owner.getDeclaredField(simple?"oplusQSSimpleHeader":"oplusQSFooterViewController");
        Method getClock=header.getType().getDeclaredMethod("getClockView");
        if(!ViewGroup.class.isAssignableFrom(container.getType())||!View.class.isAssignableFrom(getClock.getReturnType())
                ||Modifier.isStatic(getClock.getModifiers())||Modifier.isStatic(container.getModifiers())
                ||Modifier.isStatic(header.getModifiers()))throw new NoSuchMethodException(owner.getName()+" clock scale");
        container.setAccessible(true);
        header.setAccessible(true);
        getClock.setAccessible(true);
        // ART can inline both short scale setters into the panel fraction listener.
        Class<?> listener=Class.forName(owner.getName()+(simple?"$fractionChangeListener$1":
                "$qsPanelExpandFractionListener$1"),false,cl);
        deoptimize(Match.instance(listener,true,"onFractionChanged",void.class,float.class));
        // Separate mode also resets the two layers independently. Only correct a
        // scale the current callback has just written, never the previous frame.
        Method[] methods=simple?new Method[]{
            Match.instance(owner,true,"updateQSClockScale",void.class,float.class),
            Match.instance(owner,true,"updateFakeClockScale",void.class,float.class)
        }:new Method[]{owner.getDeclaredMethod("access$updateClockScale",owner,float.class)};
        for(Method method:methods){
            if(Modifier.isStatic(method.getModifiers())==simple||method.getReturnType()!=void.class)
                throw new NoSuchMethodException(method.toString());
            boolean mirror=!simple||method.getName().equals("updateFakeClockScale");
            boolean footer=!simple||!mirror;
            hook(method).intercept(chain->{
                Object result=chain.proceed();
                try{
                    Object controller=simple?chain.getThisObject():chain.getArg(0);
                    float fraction=(float)chain.getArg(simple?0:1);
                    ViewGroup layer=mirror?(ViewGroup)container.get(controller):null;
                    if(layer!=null){
                        Object notifications=notificationField==null?null:notificationField.get(controller);
                        clockIcons.updateMirror(layer,fraction,notifications instanceof View v?v:null);
                    }
                    if(Protection.Feature.CLOCK.paused()||tuning.get(Tuning.Option.SIZE)==0)return result;
                    Object host=header.get(controller);
                    if(host==null||!(getClock.invoke(host) instanceof TextView clock))return result;
                    float size=clock.getTextSize();
                    int pixels=tuning.clockPixels(clock.getResources().getDisplayMetrics().density);
                    if(size<=0||pixels<=0||size==pixels)return result;
                    float ratio=pixels/size;
                    if(footer)scaleClock(clock,fraction,ratio,false);
                    if(layer!=null)scaleClock(layer,fraction,ratio,true);
                }catch(Throwable e){warn("Clock scaling",e);}
                return result;
            });
        }
    }
    private static void scaleClock(View view,float fraction,float ratio,boolean mirror){
        float scale=Tuning.clockScale(view.getScaleX(),fraction,ratio,mirror);
        view.setScaleX(scale);
        view.setScaleY(scale);
    }
    private void setupBattery(ClassLoader cl)throws Exception{
        Battery b=new Battery(cl,fonts);
        hook(b.drawContent).intercept(chain->{
            try{
                if(b.draw((android.graphics.drawable.Drawable)chain.getThisObject(),
                        (Canvas)chain.getArg(0),(RectF)chain.getArg(1)))return null;
            }catch(Throwable error){Protection.Feature.BATTERY.error("Battery drawing",error);}
            return chain.proceed();
        });
        hook(b.iconChanged).intercept(chain->{
            Object result=chain.proceed();
            try{b.changed((ViewGroup)chain.getThisObject());}catch(Throwable error){Protection.Feature.BATTERY.error("Battery icon",error);}
            return result;
        });
        hook(b.chargeChanged).intercept(chain->{
            Object result=chain.proceed();
            try{b.updateCharge((ViewGroup)chain.getThisObject(),chain.getArg(0));}catch(Throwable error){Protection.Feature.BATTERY.error("Charging icon update",error);}
            return result;
        });
        hook(b.bindCharge).intercept(chain->{
            Object result=chain.proceed();
            try{b.updateCharge((ViewGroup)chain.getArg(1),chain.getArg(2));}catch(Throwable error){Protection.Feature.BATTERY.error("Charging icon binding",error);}
            return result;
        });
        hook(b.dispatch).intercept(chain->{
            try{b.observe((ViewGroup)chain.getThisObject());}catch(Throwable error){Protection.Feature.BATTERY.error("Battery layout",error);}
            return chain.proceed();
        });
        battery=b;b.start(inside,batteryWeight);
    }
    private ImmersiveNavigation navigation;
    private boolean frameworkLog(int priority,String message){
        try{log(priority,TAG,message);return true;}
        catch(Throwable ignored){return false;}
    }
    private void finishStartup(Context context,int priority,String message){
        boolean sent=frameworkLog(priority,message);
        startup=new StartupLog(startup.start(),startup.pid(),startup.entry(),
            startup.sent(),System.currentTimeMillis(),message,sent);
        StartupReceiver.send(context,startup);
    }
    @Override public void onPackageReady(PackageReadyParam p){
        if(!PKG.equals(p.getPackageName()) || !PKG.equals(Application.getProcessName()) || !ready.compareAndSet(false,true))return;
        ui=new Handler(Looper.getMainLooper());
        ModuleLog.event("Module","Loaded in System UI · version "+BuildConfig.VERSION_NAME);
        String entry="SystemUI entry "+BuildConfig.VERSION_NAME+" / API "+Build.VERSION.SDK_INT;
        startup=new StartupLog(System.currentTimeMillis(),android.os.Process.myPid(),entry,
            frameworkLog(Log.INFO,entry),0,"",false);
        try{
            channel=getRemotePreferences(Protocol.CHANNEL);
            lastProbe=channel.getString("probe","");
            lastClear=channel.getString("clearLogs","");
            channel.registerOnSharedPreferenceChangeListener(commands);
        }catch(Throwable e){channel=null;warn("Diagnostic registration",e);}
        ClassLoader cl=p.getClassLoader();
        watch=new NetworkWatch(ui,this::networkChanged);
        Context app=null;
        try{
            app=(Application)Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        }catch(ReflectiveOperationException|RuntimeException ignored){}
        if(app!=null){startOnce(app,cl);return;}
        // PackageReady can precede the first usable SystemUI Context.
        try{
            hook(Application.class.getDeclaredMethod("attach",Context.class)).intercept(chain->{
                if(chain.getArg(0) instanceof Context context)startOnce(context,cl);
                return chain.proceed();
            });
        }catch(Throwable e){
            warn("Startup protection hook",e);
            startOnce(null,cl);
        }
    }
    private final AtomicBoolean started=new AtomicBoolean();
    private void startOnce(Context context,ClassLoader cl){
        if(context!=null&&!PKG.equals(context.getPackageName()))return;
        if(!started.compareAndSet(false,true))return;
        StartupReceiver.send(context,startup);
        try{
            Protection.alert=message->ui.post(()->protectionChanged(message));
            if(context!=null&&ProcessDiagnostics.crashLoop(context,channel)){
                ModuleLog.event("Startup protection",Protection.BOOT);
                hooks.put("Startup protection","Skipped all UI changes");
                finishStartup(context,Log.WARN,"Startup protection · Skipped all UI changes");
                Protection.publish(Protection.BOOT);
                return;
            }
            installFeatures(context,cl);
            // Only fixed feature labels and exception classes, never throwable messages.
            finishStartup(context,Log.INFO,"Ready · Settings channel="+(prefs!=null?"Connected":"Disconnected")+
                " · Diagnostics channel="+(channel!=null?"Connected":"Disconnected")+" · Interfaces matched at startup="+
                Integer.bitCount(features())+"/"+Match.COUNT+(skipped.length()==0?"":" · Skipped: "+skipped));
        }catch(Throwable e){
            finishStartup(context,Log.ERROR,"Initialization failed · "+e.getClass().getName());
            warn("Startup initialization",e);
        }
        finally{initialized=true;}
    }
    private void protectionChanged(String message){
        if(!message.equals(Protection.notice()))return;
        if(navigation!=null&&Protection.Feature.NAV.paused())try{navigation.restore();}
        catch(RuntimeException|LinkageError e){ModuleLog.error("Restoring the navigation bar",e);}
        try{
            if(battery!=null&&Protection.Feature.BATTERY.paused())battery.stop();
            if(Protection.Feature.VPN.paused()){refreshVpn();redraw();}
            if(Protection.Feature.STACKED.paused())updateMobiles();
            if(Protection.Feature.NOTIFICATIONS.paused())clockIcons.restoreNotifications();
            if(statusReturn!=null&&(Protection.Feature.RETURN.paused()||Protection.Feature.CLOCK.paused()))
                statusReturn.stop();
        }catch(RuntimeException|LinkageError e){ModuleLog.error("Restoring the system layout",e);}
        ui.postDelayed(()->{
            if(!message.equals(Protection.notice()))return;
            try{
                Application app=(Application)Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
                if(app!=null)android.widget.Toast.makeText(app,TAG+" · "+message+"\nOpen the module for details.",android.widget.Toast.LENGTH_LONG).show();
            }catch(Exception|LinkageError e){ModuleLog.error("Protection alert",e);}
        },1500);
    }
    private void installFeatures(Context context,ClassLoader cl){
        try{prefs=getRemotePreferences("icons");prefs.registerOnSharedPreferenceChangeListener(listener);refresh();}
        catch(Throwable e){prefs=null;hooks.put("Settings channel",Match.reason(e));warn("Settings channel",e);}
        if(prefs!=null){
            install("Built-in icons hook",cl,loader->{
                styleEnabled=prefs.getBoolean("style",true);
                if(styleEnabled){
                    StatusStyle candidate=new StatusStyle(this);
                    if(context!=null)candidate.prepare(context);
                    else candidate.start();
                    style=candidate;
                }
            });
            try{
                if(prefs.getBoolean(Protocol.IMMERSIVE_NAV,false))
                    install("Immersive gesture bar",cl,loader->{
                        navigation=new ImmersiveNavigation(this,loader);
                        refreshNavigation();
                    });
            }catch(RuntimeException e){warn("Reading immersive gesture bar settings",e);}
            batteryHook=install("Battery layout",cl,this::setupBattery);
            install("Status bar clock",cl,this::setupClock);
            install("Clock font weight",cl,loader->clocks.installWeight(this,loader));
            install("Clock display diagnostics",cl,loader->clocks.diagnostics.installModel(this,loader));
            install("Clock area diagnostics",cl,loader->clocks.diagnostics.installArea(this,loader));
            install("ColorOS clock measurement",cl,loader->clocks.installMeasure(this,loader));
            install("Icon after the clock",cl,loader->clockIcons.installStatus(this,loader));
            install("Hide the icon after the clock on the lock screen",cl,loader->clockIcons.installKeyguard(this,loader,this::onUnlock));
            install("Auto location icon",cl,loader->clockIcons.installLocation(this,loader));
            install("Clock capsule",cl,loader->clocks.installCapsule(this,loader));
            refreshReturn=()->{
                try{
                    if(statusReturn==null&&prefs.getBoolean(ReturnPolicy.ENABLED,false)){
                        StatusReturn control=new StatusReturn(clocks,clockIcons,fonts);
                        if(install("Status bar back hook",cl,loader->control.install(context,loader,this)))
                            statusReturn=control;
                    }
                    if(statusReturn!=null)statusReturn.configure(prefs);
                }catch(Throwable e){warn("Status bar back settings",e);}
            };
            refreshReturn.run();
            install("Screen recording state",cl,loader->clockIcons.events.installRecording(this,loader));
            install("Call, navigation and screen recording notifications",cl,loader->clockIcons.events.installNotices(this,loader));
            install("Sleep and driving modes",cl,loader->clockIcons.events.installZen(this,loader));
            install("Game mode",cl,loader->clockIcons.events.installGame(this,loader));
            install("Hide the icon after the clock in the shade",cl,loader->clockIcons.installClockMirror(this,loader));
            install("Match notification icons to clock size",cl,loader->clockIcons.installNotifications(this,loader));
            install("Shade clock measurement",cl,loader->clocks.installHeader(this,loader));
            install("Icon size and spacing",cl,this::setupIcons);
            install("Seamless shade transition",cl,this::setupMirrors);
            install("Split shade clock transition",cl,loader->setupClockMotion(loader,true));
            install("Combined shade clock transition",cl,loader->setupClockMotion(loader,false));
            install("Split shade clock scaling",cl,loader->setupClockScale(loader,true));
            install("Combined shade clock scaling",cl,loader->setupClockScale(loader,false));
            install("Icon after the clock in split Control Center",cl,this::setupControlCenterClock);
            plainHook=install("Single-row signal",cl,this::setupPlain);
            if(plainHook)install("Single-row network type model",cl,this::setupPlainModel);
            boolean stacked=!icons.separateSlots();
            if(stacked){
                install("Dynamic Compose toggles",cl,this::setupState);
                textHook=install("Network type text",cl,this::setupText);
                install("Stacked roaming R",cl,this::setupRoaming);
                arrowHook=install("Data arrows",cl,this::setupArrows);
            }else hooks.put("Signal layout","Separate SIM slots, no stacked view");
            wifiHook=install("Wi-Fi badge",cl,this::setupWifi);
            if(wifiHook){
                vpnHook=install("VPN icon",cl,this::setupVpn);
                if(vpnHook&&!install("VPN status",cl,this::setupSecurity))
                    hooks.put("VPN status source","Using network callbacks");
            }else hooks.put("Merge VPN badge","Skipped · Missing Wi-Fi view");
            if(stacked){
                if((textHook&&getRat!=null)||wifiHook)mobileHook=install("Dual SIM signal",cl,this::setupMobile);
                else hooks.put("Dual SIM signal","Skipped · No network type model or Wi-Fi view");
            }
            install("Live Alerts spacing",cl,this::setupCloud);
            if(mobileHook&&wifiHook&&wifiOffset!=null&&mobileOffset!=null)
                install("Network handover spacing",cl,this::setupHandover);
        }
        ModuleLog.event("Module","Initialization complete");
    }
}


package io.github.berucrypt02.iossignalnext;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import static io.github.berucrypt02.iossignalnext.ClockHistory.Source.*;

/** Observe the ROM's decisions separately from what reaches the view hierarchy. */
final class ClockDiagnostics {
    private final ClockHistory history=new ClockHistory();
    private Method shift;
    private static final String MODEL_CLASS="com.oplus.systemui.statusbar.pipeline.shared.ui.viewmodel.OplusHomeStatusBarViewModelImpl";
    private int nextId;
    private int shade=-1;
    private void event(ClockHistory.Source source,String details){
        history.add(SystemClock.elapsedRealtime(),source,details);
    }
    void error(String stage,Throwable failure){
        ModuleLog.error("Clock · "+stage,failure);
        event(ERROR,stage+" "+failure.getClass().getSimpleName());
    }
    void clear(){history.clear();}
    String report(){return history.report(SystemClock.elapsedRealtime());}
    void trackShift(Method method){shift=method;}
    private String drawShift(TextView view){
        if(shift==null||!shift.getDeclaringClass().isInstance(view))return "";
        try{return " drawDx="+shift.invoke(view);}
        catch(ReflectiveOperationException|RuntimeException e){return " drawDx=unknown";}
    }

    // Optional, ROM-specific observers. Never alter arguments, results or suspension.
    private static Field field(Class<?> owner,String name)throws ReflectiveOperationException{
        Field f=owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
    void installModel(XposedInterface module,ClassLoader loader)throws Exception{
        Class<?> type;
        try{type=Match.owner(loader,MODEL_CLASS+"$isClockVisibleWithSeedling$1");}
        catch(ClassNotFoundException legacy){
            Class<?> clock=Match.owner(loader,"com.oplus.systemui.statusbar.widget.StatClock");
            module.hook(Match.instance(clock,true,"setClockVisibleByModel",void.class,boolean.class)).intercept(chain->{
                Object result=chain.proceed();
                event(MODEL,"modelVisible="+chain.getArg(0));
                return result;
            });
            return;
        }
        Field base=field(type,"L$0"),overlap=field(type,"Z$0");
        Method visibility=Match.instance(Match.owner(loader,Protocol.SYSTEM+
            ".statusbar.pipeline.shared.ui.model.VisibilityModel"),true,"getVisibility",int.class);
        module.hook(Match.instance(type,true,"invokeSuspend",Object.class,Object.class)).intercept(chain->{
            Object result=chain.proceed();
            try{
                Object task=chain.getThisObject();
                event(MODEL,"baseVisibility="+vis((int)visibility.invoke(base.get(task)))+
                    " Live Alerts overlap="+overlap.getBoolean(task)+" result="+vis((int)visibility.invoke(result)));
            }catch(ReflectiveOperationException|RuntimeException e){error("Visibility decision",e);}
            return result;
        });
    }
    void installArea(XposedInterface module,ClassLoader loader)throws Exception{
        Class<?> type;
        try{type=Match.owner(loader,MODEL_CLASS+"$seedlingIntersectsMinutesArea$1");}
        catch(ClassNotFoundException legacy){
            Class<?> clock=Match.owner(loader,"com.oplus.systemui.statusbar.widget.StatClock");
            Method hidden=Match.instance(clock,true,"isHidden",boolean.class);
            module.hook(Match.instance(clock,true,"onHiddenChanged",void.class,java.util.ArrayList.class,boolean.class)).intercept(chain->{
                Object result=chain.proceed();
                try{
                    if(chain.getArg(0) instanceof List<?> areas)
                        event(AREA,"hiddenAreas="+areas.size()+" scaled="+chain.getArg(1)+" overlap="+hidden.invoke(chain.getThisObject()));
                }catch(ReflectiveOperationException|RuntimeException e){error("Exclusion areas",e);}
                return result;
            });
            return;
        }
        Field state=field(type,"L$0"),minutes=field(type,"L$1");
        Method hidden=Match.owner(loader,"com.oplus.systemui.statusbar.pipeline.shared.domain.model.StatClockSeedlingState")
            .getMethod("getHiddenAreas");
        Class<?> pair=Class.forName("kotlin.Pair",false,loader);
        Method first=pair.getMethod("getFirst"),second=pair.getMethod("getSecond");
        module.hook(Match.instance(type,true,"invokeSuspend",Object.class,Object.class)).intercept(chain->{
            Object result=chain.proceed();
            try{
                Object task=chain.getThisObject(),range=minutes.get(task);
                if(result instanceof Boolean hit){
                    String span=range==null?"not laid out":(Integer)first.invoke(range)+".."+(Integer)second.invoke(range);
                    StringBuilder line=new StringBuilder("timeTextX=").append(span).append(" overlap=").append(hit);
                    if(hidden.invoke(state.get(task)) instanceof List<?> areas){
                        line.append(" hiddenAreas=").append(areas.size());
                        for(int i=0;i<Math.min(areas.size(),4);i++)
                            if(areas.get(i) instanceof Rect r)line.append(' ').append(r.toShortString());
                    }else line.append(" hiddenAreas=unknown");
                    event(AREA,line.toString());
                }
            }catch(ReflectiveOperationException|RuntimeException e){error("Exclusion areas",e);}
            return result;
        });
    }

    void shade(float fraction){
        int phase=fraction<=0?0:fraction>=1?2:1;
        if(phase==shade)return;
        shade=phase;
        event(SHADE,phase==0?"Collapsed":phase==2?"Expanded":"In transition");
    }
    void badge(int width,boolean avoided){
        event(BADGE,"iconWidth="+width+"px hiddenForOverlap="+avoided);
    }
    private static String vis(int v){
        return v==View.VISIBLE?"VISIBLE":v==View.INVISIBLE?"INVISIBLE":v==View.GONE?"GONE":String.valueOf(v);
    }
    private static String geometry(View v){
        return vis(v.getVisibility())+" "+v.getWidth()+"x"+v.getHeight()+" α="+v.getAlpha()+
            " scale="+v.getScaleX()+","+v.getScaleY()+" offset="+v.getTranslationX()+","+v.getTranslationY();
    }
    String snapshot(TextView v,int id,int badge,long draw){
        int[] xy=new int[2];
        v.getLocationOnScreen(xy);
        Rect bounds=new Rect();
        StringBuilder out=new StringBuilder("\n#").append(id).append(' ').append(v.getClass().getSimpleName())
            .append(' ').append(geometry(v)).append(" shown=").append(v.isShown())
            .append(" window=").append(vis(v.getWindowVisibility()))
            .append(" screenXY=").append(xy[0]).append(',').append(xy[1])
            .append(" globalVisibleRect=").append(v.getGlobalVisibleRect(bounds)?bounds.toShortString():"none")
            .append(" measured=").append(v.getMeasuredWidth()).append('x').append(v.getMeasuredHeight())
            .append(" textSize=").append(v.getTextSize()).append(" chars=").append(v.length())
            .append(" textColor=#").append(Integer.toHexString(v.getCurrentTextColor()))
            .append(" textLayoutWidth=").append(v.getLayout()==null?"none":v.getLayout().getWidth())
            .append(" padding=").append(v.getPaddingLeft()).append(',').append(v.getPaddingTop())
            .append(',').append(v.getPaddingRight()).append(',').append(v.getPaddingBottom())
            .append(" iconWidth=").append(badge).append(drawShift(v)).append(" time since last onDraw=")
            .append(draw==0?"not observed":(SystemClock.elapsedRealtime()-draw)+"ms");
        if(badge>0)out.append(ClockIcons.badgeDetails(v));
        View p=v;
        for(int depth=0;depth<6&&p.getParent() instanceof View parent;depth++){
            out.append("\n  ↑ ").append(parent.getClass().getSimpleName()).append(' ').append(geometry(parent));
            p=parent;
        }
        return out.toString();
    }
    int observe(TextView clock,boolean main){
        int id=++nextId;
        if(main){
            Observer observer=new Observer(clock,id);
            clock.addOnAttachStateChangeListener(observer);
            if(clock.isAttachedToWindow())observer.onViewAttachedToWindow(clock);
        }
        return id;
    }
    // A pre-draw listener sees changes to parents too, without hooking View globally,
    // scheduling frames or formatting a log line for each animation frame.
    private final class Observer implements View.OnAttachStateChangeListener,ViewTreeObserver.OnPreDrawListener {
        final TextView clock;
        final int id;
        int previous=-1;
        Observer(TextView clock,int id){this.clock=clock;this.id=id;}
        @Override public void onViewAttachedToWindow(View v){
            previous=-1;
            v.getViewTreeObserver().addOnPreDrawListener(this);
        }
        @Override public void onViewDetachedFromWindow(View v){
            ViewTreeObserver tree=v.getViewTreeObserver();
            if(tree.isAlive())tree.removeOnPreDrawListener(this);
            event(VIEW,"#"+id+" detached from window");
        }
        @Override public boolean onPreDraw(){
            try{
                View parent=clock.getParent() instanceof View p?p:clock;
                int flags=clock.getVisibility()|(parent.getVisibility()<<4)|(clock.getWindowVisibility()<<8);
                if(clock.isShown())flags|=1<<12;
                if(clock.length()==0)flags|=1<<13;
                if(clock.getWidth()<=clock.getCompoundPaddingLeft()+clock.getCompoundPaddingRight()
                        ||clock.getHeight()==0)flags|=1<<14;
                if((clock.getCurrentTextColor()>>>24)==0)flags|=1<<15;
                View v=clock;
                for(int depth=0;depth<=6;depth++){
                    if(v.getAlpha()<=0.001f||v.getScaleX()==0||v.getScaleY()==0){
                        flags|=(depth+1)<<16;
                        break;
                    }
                    if(!(v.getParent() instanceof View next))break;
                    v=next;
                }
                if(previous!=flags){
                    previous=flags;
                    event(VIEW,"#"+id+" "+geometry(clock)+drawShift(clock)+" chars="+clock.length()+" textAlpha="+
                        (clock.getCurrentTextColor()>>>24)+" available="+
                        (clock.getWidth()-clock.getCompoundPaddingLeft()-clock.getCompoundPaddingRight())+
                        " shown="+clock.isShown()+" window="+vis(clock.getWindowVisibility())+
                        (flags>>16==0?"":" transparentOrZeroScaleAt="+((flags>>16)-1))+" parent="+geometry(parent));
                }
            }catch(RuntimeException e){error("Pre-draw",e);}
            return true;
        }
    }
}

package io.github.berucrypt02.iossignalnext;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Collect only on request. Do not read labels, content descriptions, tags or image data. */
final class LayoutReport {
    private static final int LIMIT=22000, MAX_VIEWS=2000;
    static final Set<String> ids=Set.of("status_bar","status_bar_contents","clock_for_fake","clock",
        "oplus_qs_clock","qs_footer_clock","notificationIcons","statusIcons","system_icons","quick_qs_status_icons",
        "status_bar_end_side_container_for_fake","status_bar_start_side_content","status_bar_dot","compose_view",
        "notification_icon_area","status_bar_end_side_content","dynamic_icon_group","dynamic_icon_content",
        "system_prompt_view","prompt_view_group","status_bar_start_side_content_for_fake",
        "wifi_group","wifi_combo","wifi_signal","wifi_in","wifi_out","wifi_inout","mobile_combo","mobile_signal",
        "mobile_group","mobile_in","mobile_out","mobile_inout","mobile_type","mobile_type_text","mobile_type_image",
        "mobile_roaming_text","mobile_roaming_large","mobile_roaming","mobile_roaming_updated","mobile_roaming_space",
        "data_inout","data_inout_alone","mobile_type_alone","mobile_type_container","inout_container","battery","batteryRemainingIcon",
        "battery_content","battery_icon_view","battery_charge_icon","battery_percentage_view","battery_charge_reverse");
    static String name(View v){
        if(v.getId()!=View.NO_ID)try{return v.getResources().getResourceEntryName(v.getId());}
        catch(android.content.res.Resources.NotFoundException ignored){}
        return "-";
    }
    static String key(View v){return v.getClass().getSimpleName()+"#"+name(v)+"@"+Integer.toHexString(System.identityHashCode(v));}
    static String face(Typeface f){
        if(f==null)return "Default (null)";
        return (f==Typeface.DEFAULT?"Default":"Typeface")+"@"+Integer.toHexString(System.identityHashCode(f))+
            " weight="+f.getWeight()+" italic="+f.isItalic();
    }
    static String paint(Paint p){
        return face(p.getTypeface())+" textSize="+p.getTextSize()+" scaleX="+p.getTextScaleX()+
            " letterSpacing="+p.getLetterSpacing()+" fakeBold="+p.isFakeBoldText()+" color=#"+Integer.toHexString(p.getColor());
    }
    private static void describe(View v,StringBuilder out,int[] xy,Rect r){
        v.getLocationOnScreen(xy);
        out.append('\n').append(key(v)).append(" parent=").append(v.getParent() instanceof View parent?key(parent):"-")
            .append(" vis=").append(v.getVisibility()).append(" shown=").append(v.isShown()).append(" α=").append(v.getAlpha())
            .append(" screenXY=").append(xy[0]).append(',').append(xy[1])
            .append(" layout=").append(v.getLeft()).append(',').append(v.getTop()).append(' ').append(v.getWidth()).append('x').append(v.getHeight())
            .append(" measured=").append(v.getMeasuredWidth()).append('x').append(v.getMeasuredHeight())
            .append(" offset=").append(v.getTranslationX()).append(',').append(v.getTranslationY())
            .append(" scale=").append(v.getScaleX()).append(',').append(v.getScaleY())
            .append(" pivot=").append(v.getPivotX()).append(',').append(v.getPivotY())
            .append(" padding=").append(v.getPaddingLeft()).append(',').append(v.getPaddingTop()).append(',').append(v.getPaddingRight()).append(',').append(v.getPaddingBottom())
            .append(" visibleRect=").append(v.getGlobalVisibleRect(r)?r.toShortString():"none");
        ViewGroup.LayoutParams lp=v.getLayoutParams();
        if(lp!=null)out.append(" params=").append(lp.width).append('x').append(lp.height);
        if(lp instanceof ViewGroup.MarginLayoutParams m)
            out.append(" margins=").append(m.leftMargin).append(',').append(m.topMargin).append(',').append(m.rightMargin).append(',').append(m.bottomMargin);
        if(v instanceof TextView text)out.append(" chars=").append(text.length()).append(' ').append(paint(text.getPaint()))
            .append(" textColor=#").append(Integer.toHexString(text.getCurrentTextColor())).append(" baseline=").append(text.getBaseline());
        if(v instanceof ImageView image){
            Drawable d=image.getDrawable();
            if(d!=null)out.append(" drawable=").append(d.getClass().getSimpleName()).append(' ').append(d.getBounds().toShortString())
                .append(" α=").append(d.getAlpha()).append(" level=").append(d.getLevel()).append(" scaleType=").append(image.getScaleType());
        }
    }
    static String collect(){
        StringBuilder out=new StringBuilder("Status bar layout · px · vis: 0 visible / 4 hidden, space reserved / 8 gone, no space reserved");
        try{
            Class<?> window=Class.forName("android.view.WindowManagerGlobal");
            Object manager=window.getMethod("getInstance").invoke(null);
            Object roots=window.getMethod("getWindowViews").invoke(manager);
            ArrayDeque<View> queue=new ArrayDeque<>();
            if(roots instanceof List<?> list)for(Object obj:list)if(obj instanceof View v)queue.add(v);
            List<View> visible=new ArrayList<>(),other=new ArrayList<>(),icons=new ArrayList<>();
            int budget=MAX_VIEWS;
            while(!queue.isEmpty()&&budget-->0){
                View v=queue.remove();
                String type=v.getClass().getSimpleName();
                if(type.contains("NotificationRow")||type.contains("NotificationStack")||type.contains("RemoteViews"))continue;
                if(type.equals("StatIconView")||type.equals("StatusBarIconView")||type.equals("OplusStatusBarIconView")){
                    if(v.isShown())icons.add(v);
                    else other.add(v);
                }
                else if(ids.contains(name(v))||type.contains("StatusBarWifi")||type.contains("StatusBarMobile")
                        ||type.contains("StatusIconContainer")||type.contains("BatteryMeterView")||type.contains("BindableStatusBar")
                        ||type.contains("NotificationIconContainer")||type.contains("VpnIcon"))
                    (v.isShown()?visible:other).add(v);
                if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount()&&queue.size()<MAX_VIEWS;i++)queue.add(group.getChildAt(i));
            }
            int[] xy=new int[2];Rect r=new Rect();
            out.append(" · visibleViews=").append(visible.size()).append(" hidden=").append(other.size()).append(" visibleIcons=").append(icons.size());
            if(!queue.isEmpty())out.append(" (view limit reached)");
            for(List<View> group:List.of(visible,icons,other))for(View v:group){
                if(out.length()>=LIMIT)return out+"\n[Layout truncated]";
                try{describe(v,out,xy,r);}catch(RuntimeException e){ModuleLog.error("Read view",e);}
            }
        }catch(ReflectiveOperationException|RuntimeException e){
            ModuleLog.error("Traverse layout",e);
            out.append("\nRuntime layout unavailable: ").append(e.getClass().getSimpleName());
        }
        return out.toString();
    }
}

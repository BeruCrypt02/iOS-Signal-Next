package io.github.berucrypt02.iossignalnext;

import android.graphics.Canvas;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.*;

/** Process-local transitions. Never retain a View or format a line on every frame. */
final class DisplayHistory {
    static final Ring location=new Ring(20,480), network=new Ring(20,112), labels=new Ring(64,152);
    private static volatile int generation;
    private record Entry(long time,String text){}
    static final class Ring {
        private final ArrayDeque<Entry> entries=new ArrayDeque<>();
        private final int capacity,limit;
        private int dropped;
        Ring(int capacity,int limit){this.capacity=capacity;this.limit=limit;}
        synchronized void add(String text){
            if(entries.size()==capacity){entries.removeFirst();dropped++;}
            entries.addLast(new Entry(System.currentTimeMillis(),Protocol.bounded(text,limit)));
        }
        synchronized void clear(){entries.clear();dropped=0;}
        synchronized void append(StringBuilder out,String title,SimpleDateFormat format){
            out.append(title).append(" · ").append(entries.size()).append(" recorded, ").append(dropped).append(" overwritten\n");
            for(Entry e:entries)out.append(format.format(new Date(e.time))).append(' ').append(e.text).append('\n');
        }
    }
    static void clear(){location.clear();network.clear();labels.clear();generation++;}
    static String report(){
        var format=new SimpleDateFormat("HH:mm:ss.SSS",Locale.ROOT);
        var out=new StringBuilder("Display changes · local time · widths in px · reserved=- means unmanaged · submitted only confirms a canvas draw call\n");
        location.append(out,"Clock and location",format);
        network.append(out,"Network state and 4G/5G sources",format);
        labels.append(out,"Large network type label",format);
        return Protocol.bounded(out.toString(),Protocol.DISPLAY_LIMIT);
    }

    // Pre-draw eligibility and actual draw callbacks can change independently.
    static final class Track {
        private final String name;
        private String reason,label;
        private int epoch,room,need,reserved;
        private long lastSeen,count;
        private boolean pending;
        Track(String stage,Object host){name=stage+"@"+Integer.toHexString(System.identityHashCode(host));}
        void reset(){pending=true;}
        boolean record(String why,String rat,int room,int need,int reserved){
            lastSeen=System.currentTimeMillis();
            this.room=room;this.need=need;this.reserved=reserved;
            if(!pending&&epoch==generation&&why.equals(reason)&&rat.equals(label)){
                count++;
                return false;
            }
            epoch=generation;pending=false;reason=why;label=rat;count=1;
            labels.add(line());
            return true;
        }
        private String line(){
            return name+" "+(label.isEmpty()?"none":label)+" "+reason+" available="+room+
                (need>0?" required="+need:"")+" reserved="+(reserved<0?"-":reserved);
        }
        void appendLatest(StringBuilder out,SimpleDateFormat format){
            out.append('\n');
            if(epoch!=generation||reason==null){out.append(name).append(": no records");return;}
            out.append(format.format(new Date(lastSeen))).append(' ').append(line()).append(" consecutive=").append(count);
            if(pending)out.append(" (pre-draw state changed; no draw recorded since)");
        }
        void drawn(boolean submitted,Canvas canvas,View host,float left,float width,int color,
                   String rat,int room,int need,int reserved){
            try{
                String why=!submitted?"glyph not drawn":(color>>>24)==0?"submitted with transparent color":
                    host.getAlpha()==0?"submitted with transparent host":
                    canvas.quickReject(left,0,left+width,host.getHeight())?"submitted outside canvas clip":"submitted";
                record(why,rat,room,need,reserved);
            }catch(RuntimeException|LinkageError e){record("unknown canvas state",rat,room,need,reserved);}
        }
    }
}

package io.github.berucrypt02.iossignalnext;

import java.util.ArrayDeque;
import java.util.EnumMap;

// Shared by the UI thread and ColorOS model callbacks. Never retain views or ROM objects.
final class ClockHistory {
    enum Source { VIEW, MODEL, AREA, BADGE, SHADE, ERROR }
    static final int LIMIT=48;
    private record Event(long time,Source source,String detail){}
    private final ArrayDeque<Event> events=new ArrayDeque<>();
    private final EnumMap<Source,Event> latest=new EnumMap<>(Source.class);
    private int dropped;
    synchronized void clear(){events.clear();latest.clear();dropped=0;}

    synchronized void add(long now,Source source,String detail){
        if(detail.length()>220)detail=detail.substring(0,219)+"…";
        Event previous=latest.get(source);
        if(previous!=null&&previous.detail.equals(detail))return;
        Event event=new Event(now,source,detail);
        latest.put(source,event);
        if(events.size()==LIMIT){events.removeFirst();dropped++;}
        events.addLast(event);
    }
    synchronized String report(long now){
        StringBuilder out=new StringBuilder("\nRecent clock events · ms before capture · oldest first · dropped: ").append(dropped);
        if(events.isEmpty())return out.append("\nNo events observed").toString();
        for(Event event:events){
            out.append("\n-").append(Math.max(0,now-event.time)).append("ms ")
                .append(event.source).append(' ').append(event.detail);
        }
        for(Event event:latest.values())if(!events.contains(event))
            out.append("\nLast ").append(event.source).append(" -").append(Math.max(0,now-event.time))
                .append("ms ").append(event.detail);
        return out.toString();
    }
}

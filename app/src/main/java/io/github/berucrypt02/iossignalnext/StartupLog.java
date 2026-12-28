package io.github.berucrypt02.iossignalnext;

import java.text.SimpleDateFormat;
import java.util.*;

/** One bounded row per SystemUI start. The final update also contains the entry
 * so the two broadcasts may be delivered in either order. */
record StartupLog(long start,int pid,String entry,boolean sent,long end,String result,boolean resultSent) {
    static final String TAG="iOS-Signal-Next";
    static final int LIMIT=5;
    private static final String EMPTY="No startup records yet. Check that the latest module is loaded. Some systems restrict startup notifications.\n";

    String encode(){
        return start+"\t"+pid+"\t"+entry+"\t"+sent+"\t"+end+"\t"+result+"\t"+resultSent;
    }
    static StartupLog parse(String row){
        if(row==null||row.length()>3072||row.contains("\n")||row.contains("\r"))return null;
        String[] fields=row.split("\t",-1);
        if(fields.length!=7||!fields[2].startsWith("SystemUI entry "))return null;
        try{
            return new StartupLog(Long.parseLong(fields[0]),Integer.parseInt(fields[1]),fields[2],
                Boolean.parseBoolean(fields[3]),Long.parseLong(fields[4]),fields[5],Boolean.parseBoolean(fields[6]));
        }catch(NumberFormatException ignored){return null;}
    }
    private static List<StartupLog> rows(String history){
        List<StartupLog> rows=new ArrayList<>();
        for(String line:history.split("\n")){
            StartupLog row=parse(line);
            if(row!=null)rows.add(row);
        }
        return rows;
    }
    String merge(String history){
        List<StartupLog> rows=rows(history);
        for(StartupLog row:rows)
            if(row.start==start&&row.pid==pid&&row.end!=0&&end==0)return history;
        rows.removeIf(r->r.start==start&&r.pid==pid);
        rows.add(this);
        rows.sort(Comparator.comparingLong(StartupLog::start).reversed());
        StringJoiner output=new StringJoiner("\n");
        for(int i=0;i<Math.min(LIMIT,rows.size());i++)output.add(rows.get(i).encode());
        return output.toString();
    }
    static String render(String history,boolean logs){
        SimpleDateFormat date=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.ROOT);
        StringBuilder out=new StringBuilder(logs?
            "Copies of messages the module sent to LSPosed · excludes the original framework log · local time\n":
            "Module startup in System UI · local time · newest first · a missing completion record alone does not prove a crash\n");
        List<StartupLog> rows=rows(history);
        if(rows.isEmpty())out.append(EMPTY);
        for(StartupLog r:rows){
            String prefix=date.format(r.start)+" pid="+r.pid+" ";
            if(logs){
                if(r.sent)out.append(prefix).append(TAG).append("  ").append(r.entry).append('\n');
                if(r.resultSent)out.append(date.format(r.end)).append(" pid=").append(r.pid)
                    .append(" ").append(TAG).append("  ").append(r.result).append('\n');
                if(!r.sent||(r.end!=0&&!r.resultSent))out.append(prefix).append("Failed to write some messages to the LSPosed log\n");
            }else{
                out.append(prefix).append(r.entry.replace("SystemUI entry ","Module version ")).append("\n  ");
                if(r.end==0)out.append("No completion record received");
                else{
                    if(r.end>=r.start)out.append("Startup time: ").append(r.end-r.start).append(" ms · ");
                    out.append(r.result.replace("Ready · ","Initialization complete · "));
                }
                out.append('\n');
            }
        }
        return out.toString();
    }
}

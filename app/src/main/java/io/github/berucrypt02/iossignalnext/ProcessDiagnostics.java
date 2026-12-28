package io.github.berucrypt02.iossignalnext;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Locale;

final class ProcessDiagnostics {
    private static volatile String exitInfo="Process exit history not yet read";
    static String lastExits(){return exitInfo;}

    static boolean crashLoop(Context context,SharedPreferences channel){
        try{
            int manual=channel==null?0:channel.getInt(Protection.RESTART_PID,0);
            long restart=channel==null?0:channel.getLong(Protection.RESTART,0);
            Protection.Exits exits=new Protection.Exits(System.currentTimeMillis(),
                android.os.SystemClock.elapsedRealtime(),manual,restart);
            // Never wait indefinitely for the activity manager during boot.
            var read=new java.util.concurrent.FutureTask<Boolean>(()->{
                ActivityManager am=context.getSystemService(ActivityManager.class);
                for(ApplicationExitInfo info:am.getHistoricalProcessExitReasons(Protocol.SYSTEM,0,12)){
                    if(!Protocol.SYSTEM.equals(info.getProcessName()))continue;
                    boolean fault=switch(info.getReason()){
                        case ApplicationExitInfo.REASON_CRASH,ApplicationExitInfo.REASON_CRASH_NATIVE,
                             ApplicationExitInfo.REASON_ANR -> true;
                        default -> false;
                    };
                    if(exits.add(info.getPid(),info.getTimestamp(),fault))return true;
                }
                return false;
            });
            new Thread(read,"StatusExitCheck").start();
            return read.get(100,java.util.concurrent.TimeUnit.MILLISECONDS);
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
        }catch(Exception e){ModuleLog.error("Startup protection check",e);}
        return false;
    }

    // Only the settings application owns its handler. Do not replace SystemUI crash handling.
    static void app(SharedPreferences local){
        if(!Protocol.APP.equals(Application.getProcessName()))return;
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        if(previous==null)return;
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{
                if(!(error instanceof OutOfMemoryError))
                    local.edit().putString("appCrash","Uncaught app exception · version "+BuildConfig.VERSION_NAME+" "+
                        new java.util.Date()+"\n"+ModuleLog.trace(error)).commit();
            }finally{previous.uncaughtException(thread,error);}
        });
    }
    static String appReport(Context app,SharedPreferences local){
        exits(app);
        String crash=local.getString("appCrash","");
        return exitInfo+(crash.isEmpty()?"":"\n"+crash);
    }

    // Worker thread only. The host may have a privileged UID. Filter to the exact
    // process and never request traces, descriptions or other packages' log data.
    static void exits(Context context){
        try{
            String name=Application.getProcessName();
            if(!name.equals(context.getPackageName()))return;
            ActivityManager am=context.getSystemService(ActivityManager.class);
            StringBuilder out=new StringBuilder(name+" · process exits recorded by the system");
            SimpleDateFormat date=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT);
            int count=0;
            for(ApplicationExitInfo info:am.getHistoricalProcessExitReasons(name,0,12)){
                if(!name.equals(info.getProcessName()))continue;
                String reason=switch(info.getReason()){
                    case ApplicationExitInfo.REASON_CRASH -> "Java crash";
                    case ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash";
                    case ApplicationExitInfo.REASON_ANR -> "ANR";
                    case ApplicationExitInfo.REASON_LOW_MEMORY -> "Low memory";
                    case ApplicationExitInfo.REASON_SIGNALED -> "Terminated by signal";
                    case ApplicationExitInfo.REASON_USER_REQUESTED -> "User request";
                    default -> "Reason code "+info.getReason();
                };
                out.append("\n").append(date.format(info.getTimestamp())).append("  ").append(reason)
                    .append(" status=").append(info.getStatus());
                if(++count>=4)break;
            }
            exitInfo=out.append(count==0?": none":"").toString();
        }catch(RuntimeException e){
            exitInfo="Access to process exit history is restricted";
            ModuleLog.error("Process exit history",e);
        }
    }
}

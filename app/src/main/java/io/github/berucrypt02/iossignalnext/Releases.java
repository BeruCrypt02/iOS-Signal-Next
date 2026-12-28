package io.github.berucrypt02.iossignalnext;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.json.*;

final class Releases {
    private static final String REPO="BeruCrypt02/iOS-Signal-Next";
    private static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
    static final String PROJECT_URL="https://github.com/"+REPO;
    static final String WEB=PROJECT_URL+"/releases/";
    private static final String TAG="[vV]?[0-9]{1,9}(\\.[0-9]{1,9}){0,3}";
    private static final String APK="[A-Za-z0-9_+-][A-Za-z0-9._+-]*\\.apk";
    final String version,url,notes,error;
    final boolean apk;

    private Releases(String version,String url,boolean apk,String notes,String error){
        this.version=version;this.url=url;this.apk=apk;this.notes=notes;this.error=error;
    }
    private static Releases failure(String message){
        return new Releases(null,null,false,"",message);
    }
    // Main thread only. One schedule per process, shared across Activity recreations.
    static final class CheckSchedule {
        private LocalDate lastAutomaticDay;
        private boolean running,manualRequested;

        boolean start(boolean manual,LocalDate today){
            if(manual)manualRequested=true;
            else if(today.equals(lastAutomaticDay))return false;
            if(running)return false;
            if(!manual)lastAutomaticDay=today;
            running=true;
            return true;
        }
        boolean running(){return running;}
        boolean finish(){
            boolean requested=manualRequested;
            running=manualRequested=false;
            return requested;
        }
    }
    boolean shouldPrompt(String installed,String lastShown){
        return newerThan(installed)&&!version.equals(lastShown);
    }
    static Releases cachedUpdate(String url,String installed,String notes){
        if(url==null||!url.startsWith(WEB))return null;
        String[] parts=url.substring(WEB.length()).split("/",-1);
        boolean apk=parts.length==3&&parts[0].equals("download")&&parts[2].replace("%2B","+").matches(APK);
        if(!apk&&!(parts.length==2&&parts[0].equals("tag")))return null;
        if(!parts[1].matches(TAG))return null;
        Releases result=new Releases(parts[1].replaceFirst("^[vV]",""),url,apk,notes,null);
        return result.newerThan(installed)?result:null;
    }
    boolean newerThan(String installed){
        if(version==null)return false;
        String[] a=version.split("\\."),b=installed.split("\\.");
        for(int i=0;i<Math.max(a.length,b.length);i++){
            int latest=i<a.length?Integer.parseInt(a[i]):0;
            int local=i<b.length?Integer.parseInt(b[i]):0;
            if(latest!=local)return latest>local;
        }
        return false;
    }
    static Releases parse(int status,String json)throws JSONException{
        if(status==404)return failure("No public releases found. For private releases, sign in to GitHub in your browser.");
        if(status==403||status==429)return failure("GitHub is limiting requests. Try again later.");
        if(status!=200)return failure("GitHub is unavailable. Try again later.");
        JSONObject data=new JSONObject(json);
        String tag=data.optString("tag_name","");
        if(data.optBoolean("draft")||data.optBoolean("prerelease")||
            !tag.matches(TAG))
            return failure("No valid stable release found.");
        String version=tag.replaceFirst("^[vV]","");
        JSONArray assets=data.optJSONArray("assets");
        String apkUrl=null;
        for(int i=0;assets!=null&&i<assets.length();i++){
            JSONObject asset=assets.getJSONObject(i);
            String name=asset.optString("name","");
            if(!"uploaded".equals(asset.optString("state"))||!name.matches(APK))continue;
            String url=WEB+"download/"+tag+"/"+name;
            // GitHub encodes the '+' in a build suffix as %2B in its asset URL.
            String published=asset.optString("browser_download_url");
            if(!url.equals(published)&&!url.replace("+","%2B").equals(published))continue;
            // Let the user choose on GitHub when there are multiple builds.
            if(apkUrl!=null){apkUrl=null;break;}
            apkUrl=published;
        }
        String notes=data.opt("body") instanceof String body?body:"";
        return new Releases(version,apkUrl!=null?apkUrl:WEB+"tag/"+tag,apkUrl!=null,notes,null);
    }
    static Releases latest(){
        HttpURLConnection connection=null;
        try{
            connection=(HttpURLConnection)new URL(API).openConnection();
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(8000);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept","application/vnd.github+json");
            connection.setRequestProperty("User-Agent","iOS-Signal-Next");
            int status=connection.getResponseCode();
            if(status!=200)return parse(status,"");
            try(InputStream in=connection.getInputStream()){
                byte[] bytes=in.readNBytes(512*1024+1);
                if(bytes.length>512*1024)return failure("Release details are too large. Try again later.");
                return parse(status,new String(bytes,StandardCharsets.UTF_8));
            }
        }catch(JSONException e){ModuleLog.error("Parse release",e);
            return failure("Could not read release details from GitHub.");
        }catch(IOException|SecurityException e){ModuleLog.error("Check for updates",e);
            return failure("Could not reach GitHub. Check your connection and try again.");
        }finally{
            if(connection!=null)connection.disconnect();
        }
    }
}

package io.github.berucrypt02.iossignalnext;

import android.content.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.*;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONException;
import org.json.JSONObject;
import io.github.berucrypt02.iossignalnext.Tuning.Option;

final class Presets {
    private static final String FEED=BuildConfig.PRESET_ENDPOINT;
    static final String MINE="mine",FAVORITES="favorites",HISTORY="history",COMMUNITY="community."+FEED;
    private static final int OPEN=21,SAVE=22;
    private final androidx.activity.result.ActivityResultLauncher<Intent> picker,writer;
    private final Tuning current=new Tuning();
    private SharedPreferences library,settings;
    int tab;
    boolean fetching,uploading,loaded,modern,ratSupported,admin,settingsSupported;
    private static final String STAR_DIRTY="pendingStars";
    private String pendingFile;
    String feedError="";
    private final Panel host;
    List<Preset> feed=List.of(),stars=List.of(),mine=List.of(),history=List.of();
    boolean unreadable;

    Presets(Panel host,Bundle state){
        this.host=host;
        picker=host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            result->documentResult(OPEN,result.getResultCode(),result.getData()));
        writer=host.registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            result->documentResult(SAVE,result.getResultCode(),result.getData()));
        library=host.getSharedPreferences("presets",Context.MODE_PRIVATE);
        if(state!=null){tab=state.getInt("tab");pendingFile=state.getString("export");}
    }
    void enter(){if(tab!=2&&!loaded&&!fetching)sync();else render();}
    void select(int index){tab=index;enter();}
    void saveState(Bundle state){
        state.putInt("tab",tab);state.putString("export",pendingFile);
    }
    int dpi(){return host.getResources().getDisplayMetrics().densityDpi;}
    private void toast(int message){host.toast(host.getString(message));}
    private boolean readSettings(){
        settings=null;
        try{
            var s=Screen.service;
            if(s!=null&&s.getScope().contains(Protocol.SYSTEM)){
                SharedPreferences prefs=s.getRemotePreferences("icons");
                current.read(o->prefs.getInt(o.key,o.initial));
                settings=prefs;
            }
        }catch(RuntimeException ignored){ModuleLog.error("Preset settings",ignored);}
        if(settings==null)current.read(o->o.initial);
        return settings!=null;
    }
    private List<Preset> items(String key)throws JSONException{
        return Preset.catalog(library.getString(key,"[]"));
    }
    private boolean save(String key,List<Preset> values)throws JSONException{
        return library.edit().putString(key,Preset.encode(values)).commit();
    }
    private List<Preset> favorites()throws JSONException{
        if(library.contains(FAVORITES))return items(FAVORITES);
        List<Preset> mine=items(MINE);
        List<Preset> found=Preset.legacyFavorites(mine,items(COMMUNITY),items(HISTORY));
        if(mine.isEmpty()||library.contains(COMMUNITY)||!found.isEmpty())save(FAVORITES,found);
        return found;
    }
    void toggleFavorite(Preset p){
        try{
            List<Preset> next=favorites();
            boolean wasFavorite=next.removeIf(p::sameAs);
            if(!wasFavorite){
                if(next.size()>=30){toast(R.string.preset_star_limit);return;}
                next.add(0,p);
            }
            if(!library.edit().putString(FAVORITES,Preset.encode(next))
                    .putBoolean(STAR_DIRTY,p.id>0||library.getBoolean(STAR_DIRTY,false)).commit()){
                toast(R.string.preset_star_failed);return;
            }
            render();
            if(p.id>0)sync();
            toast(wasFavorite?R.string.preset_star_removed:R.string.preset_star_added);
        }catch(JSONException e){ModuleLog.error("Starred presets",e);toast(R.string.preset_star_unreadable);}
    }
    private void render(){
        if(host.isDestroyed())return;
        unreadable=false;
        try{
            stars=favorites();
            feed=items(COMMUNITY);
            feed.sort(Comparator.comparing(p->!same(p)));
            if(tab==2){
                mine=items(MINE);
                mine.removeIf(p->p.in(stars));
                history=items(HISTORY);
                for(int i=0;i<stars.size();i++){
                    Preset p=stars.get(i);
                    for(Preset online:feed)if(online.sameAs(p)){stars.set(i,online);break;}
                }
            }
        }catch(JSONException e){ModuleLog.error("Read presets",e);unreadable=true;}
        host.catalogChanged();
    }
    boolean same(Preset p){return Build.MODEL.equalsIgnoreCase(p.model);}
    private Preset snapshot(String name,String author){
        Preset p=new Preset(name,author,Build.MODEL,DeviceNames.system(),dpi());
        p.market=DeviceNames.presetMarket();
        for(Option o:Option.values())p.values.put(o,current.get(o));
        if(settings!=null)p.settings.putAll(Preset.snapshotSettings(settings));
        return p;
    }
    void review(Preset p){
        if(!readSettings()){toast(R.string.preset_check_scope);return;}
        EnumSet<Option> layout=EnumSet.noneOf(Option.class);
        LinkedHashSet<String> display=new LinkedHashSet<>();
        boolean warning=!same(p)||p.dpi!=dpi();
        int count=0;
        for(Option o:p.values.keySet()){
            int next=p.values.get(o);
            if(current.get(o)==next)continue;
            count++;
            layout.add(o);
        }
        Map<String,Object> beforeSettings=Collections.emptyMap();
        if(!p.settings.isEmpty()){
            beforeSettings=Preset.snapshotSettings(settings);
            for(Map.Entry<String,Object> entry:p.settings.entrySet())if(!entry.getValue().equals(beforeSettings.get(entry.getKey()))){
                count++;
                display.add(entry.getKey());
            }
        }
        if(count==0){toast(R.string.preset_matches);return;}
        Selection selection=new Selection(p,layout,display,warning,beforeSettings);
        host.confirm(host.getString(R.string.preset_choose_changes),host.getString(R.string.preset_apply_selected),
            ()->applyPreset(p,selection),selection.summary,selection.view);
    }
    private final class Selection {
        final LinearLayout view=new LinearLayout(host);
        final TextView summary=new TextView(host);
        final EnumMap<Option,CheckBox> layout=new EnumMap<>(Option.class);
        final LinkedHashMap<String,CheckBox> display=new LinkedHashMap<>();
        final Preset preset;
        final Map<String,Object> beforeSettings;
        final boolean warning;
        Selection(Preset p,EnumSet<Option> options,Set<String> settings,boolean warning,Map<String,Object> beforeSettings){
            preset=p;
            this.warning=warning;
            this.beforeSettings=beforeSettings;
            view.setOrientation(LinearLayout.VERTICAL);
            view.setPadding(0,dp(4),0,dp(4));
            summary.setTextSize(14);
            summary.setTextColor(host.appearance.getPalette().getPreviewInk());
            summary.setPadding(0,0,0,0);
            CheckBox pending=null;
            for(Option option:options){
                CheckBox box=check(option.title+"\n"+option.display(p.values.get(option)));
                layout.put(option,box);
                if(pending==null)pending=box;else{pair(pending,box);pending=null;}
            }
            for(String key:settings){
                CheckBox box=check(Preset.settingTitle(key)+"\n"+Preset.settingText(key,p.settings.get(key)));
                display.put(key,box);
                if(pending==null)pending=box;else{pair(pending,box);pending=null;}
            }
            if(pending!=null)pair(pending,null);
            refreshSummary();
        }
        private CheckBox check(String text){
            CheckBox box=new CheckBox(host);
            box.setSingleLine(false);box.setTextSize(13);box.setText(text);
            box.setIncludeFontPadding(false);box.setMinHeight(dp(48));
            int accent=host.appearance.getPalette().accentArgb();
            int sub=host.appearance.getPalette().subArgb();
            box.setTextColor(accent);
            box.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                new int[]{accent,sub}));
            box.setPadding(0,dp(5),dp(3),dp(5));box.setChecked(true);
            box.setOnCheckedChangeListener((button,checked)->{
                button.setTextColor(checked?accent:sub);
                refreshSummary();
            });
            view.addView(box,new LinearLayout.LayoutParams(-1,-2));
            box.setVisibility(View.GONE);
            return box;
        }
        private void pair(CheckBox first,CheckBox second){
            view.removeView(first);
            if(second!=null)view.removeView(second);
            LinearLayout row=new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setWeightSum(2f);
            LinearLayout.LayoutParams firstParams=new LinearLayout.LayoutParams(0,-2,1f);
            firstParams.setMargins(0,dp(2),0,dp(2));
            row.addView(first,firstParams);
            if(second!=null){
                LinearLayout.LayoutParams secondParams=new LinearLayout.LayoutParams(0,-2,1f);
                secondParams.setMargins(0,dp(2),0,dp(2));
                row.addView(second,secondParams);
            }
            else row.addView(new View(host),new LinearLayout.LayoutParams(0,-2,1f));
            view.addView(row,new LinearLayout.LayoutParams(-1,-2));
            first.setVisibility(View.VISIBLE);
            if(second!=null)second.setVisibility(View.VISIBLE);
        }
        private int dp(float value){
            return Math.round(value*host.getResources().getDisplayMetrics().density);
        }
        private void refreshSummary(){
            StringBuilder text=new StringBuilder();
            if(warning)text.append(host.getString(R.string.preset_mismatch)).append("\n\n");
            for(Map.Entry<Option,CheckBox> entry:layout.entrySet())if(entry.getValue().isChecked()){
                Option option=entry.getKey();
                text.append(option.title).append("  ").append(option.display(current.get(option))).append(" → ")
                    .append(option.display(preset.values.get(option))).append('\n');
            }
            for(Map.Entry<String,CheckBox> entry:display.entrySet())if(entry.getValue().isChecked()){
                String key=entry.getKey();
                text.append(Preset.settingTitle(key)).append("  ")
                    .append(Preset.settingText(key,beforeSettings.get(key))).append(" → ")
                    .append(Preset.settingText(key,preset.settings.get(key))).append('\n');
            }
            if(text.length()==0)text.append(host.getString(R.string.preset_none_selected));
            summary.setText(text.toString());
        }
    }
    private void applyPreset(Preset p,Selection selection){
        if(!readSettings()){toast(R.string.preset_lsposed_disconnected);return;}
        try{
            EnumSet<Option> chosen=EnumSet.noneOf(Option.class);
            for(Map.Entry<Option,CheckBox> entry:selection.layout.entrySet())if(entry.getValue().isChecked())chosen.add(entry.getKey());
            LinkedHashMap<String,Object> chosenSettings=new LinkedHashMap<>();
            for(Map.Entry<String,CheckBox> entry:selection.display.entrySet())if(entry.getValue().isChecked())chosenSettings.put(entry.getKey(),p.settings.get(entry.getKey()));
            if(chosen.isEmpty()&&chosenSettings.isEmpty()){toast(R.string.preset_none_selected);return;}
            List<Preset> history=items(HISTORY);
            history.add(0,snapshot(new SimpleDateFormat("MM-dd HH:mm:ss",Locale.CHINA).format(new Date()),Preset.AUTO_BACKUP));
            if(!save(HISTORY,history.subList(0,Math.min(5,history.size())))){toast(R.string.preset_backup_failed);return;}
            SharedPreferences.Editor editor=settings.edit();
            for(Option o:chosen)editor.putInt(o.key,p.values.get(o));
            Preset.writeSettings(editor,chosenSettings);
            boolean size=chosen.contains(Option.SIZE);
            if(!editor.commit()){toast(R.string.preset_layout_failed);return;}
            ModuleLog.event("Preset","Applied layout="+chosen.size()+" display="+chosenSettings.size());
            if(p.id>0&&!chosen.isEmpty())recordUse(p);
            host.refreshPage();render();
            toast(size?R.string.preset_size_applied:R.string.preset_applied);
        }catch(JSONException|RuntimeException e){ModuleLog.error("Apply preset",e);toast(R.string.preset_apply_failed);}
    }
    void saveLayout(String title,String author){
        if(!readSettings()){toast(R.string.preset_connect_first);return;}
        store(snapshot(title.isEmpty()?Preset.layoutName(DeviceNames.presetMarket()):title,author.isEmpty()?Preset.ANONYMOUS:author));
    }
    void importText(String text){
        try{store(Preset.file(text));}
        catch(JSONException e){ModuleLog.error("Import preset",e);toast(R.string.preset_invalid);}
    }
    private void store(Preset p){
        try{
            List<Preset> mine=items(MINE);
            if(mine.size()>=30){toast(R.string.preset_save_limit);return;}
            String json=p.json().toString();
            if(p.in(mine)){toast(R.string.preset_duplicate);return;}
            mine.add(0,Preset.file(json));
            if(!save(MINE,mine)){toast(R.string.preset_save_failed);return;}
            tab=2;render();toast(R.string.preset_saved);
        }catch(JSONException e){ModuleLog.error("Save preset",e);toast(R.string.preset_check_fields);}
    }
    void remove(Preset p){
        try{
            List<Preset> mine=items(MINE);
            mine.removeIf(p::sameAs);
            if(save(MINE,mine))render();else toast(R.string.preset_delete_failed);
        }catch(JSONException e){ModuleLog.error("Delete preset",e);toast(R.string.preset_delete_failed);}
    }
    void shareText(Preset p){
        try{
            Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,p.json().toString());
            host.startActivity(Intent.createChooser(send,host.getString(R.string.preset_share_title)));
        }catch(JSONException|ActivityNotFoundException e){ModuleLog.error("Share preset",e);toast(R.string.preset_share_failed);}
    }
    void open(){
        try{
            picker.launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*"));
        }catch(ActivityNotFoundException e){ModuleLog.error("Choose file",e);toast(R.string.preset_no_picker);}
    }
    void export(Preset p){
        try{
            pendingFile=p.json().toString(2);
            writer.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE,"statusbar-"+p.model.replaceAll("[^A-Za-z0-9_-]","_")+".json"));
        }catch(JSONException|ActivityNotFoundException e){ModuleLog.error("Export preset",e);toast(R.string.preset_export_failed);}
    }
    private void documentResult(int request,int result,Intent data){
        if(result!=android.app.Activity.RESULT_OK||data==null||data.getData()==null||(request!=OPEN&&request!=SAVE))return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){toast(R.string.preset_choose_document);return;}
        String file=pendingFile;pendingFile=null;
        new Thread(()->{
            try{
                if(request==OPEN){
                    try(InputStream in=host.getContentResolver().openInputStream(uri)){
                        Preset p=Preset.file(Preset.read(in,Preset.FILE_LIMIT));
                        host.runOnUiThread(()->{if(!host.isDestroyed())store(p);});
                    }
                }else if(file!=null){
                    try(OutputStream out=host.getContentResolver().openOutputStream(uri,"wt")){
                        out.write(file.getBytes(StandardCharsets.UTF_8));
                    }
                    host.runOnUiThread(()->toast(R.string.preset_exported));
                }
            }catch(IOException|JSONException|RuntimeException e){ModuleLog.error("Preset file",e);
                host.runOnUiThread(()->toast(request==OPEN?R.string.preset_import_failed:R.string.preset_export_failed));
            }
        },"PresetFile").start();
    }
    Preset capture(Preset original){
        if(uploading||fetching)return null;
        if(!readSettings()){toast(R.string.preset_check_scope);return null;}
        return original==null?snapshot(Preset.DEFAULT_NAME,Preset.ANONYMOUS):snapshot(original.name,original.author);
    }
    boolean publish(Preset preset,Preset original,String title,String by,boolean includeSettings){
        if(uploading||fetching){toast(R.string.preset_retry_later);return false;}
        if(includeSettings&&!settingsSupported){toast(R.string.preset_refresh_first);return false;}
        try{
            JSONObject data=preset.submission(modern,includeSettings,title.isEmpty()?preset.name:title,by);
            if(!ratSupported){
                if(preset.values.getOrDefault(Option.RAT,100)!=100)throw new JSONException("RAT");
                data.getJSONObject("values").remove(Option.RAT.name());
            }
            if(original!=null)data=new JSONObject().put("action","edit").put("id",original.id).put("preset",data);
            upload(data.toString(),host.getString(original==null?R.string.preset_published:R.string.preset_updated));
            return true;
        }catch(JSONException e){ModuleLog.error("Preset options",e);toast(R.string.preset_unsupported);return false;}
    }
    private static HttpURLConnection connect()throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(FEED).openConnection();
        c.setConnectTimeout(8000);c.setReadTimeout(12000);
        c.setInstanceFollowRedirects(false);c.setUseCaches(false);
        c.setRequestProperty("X-Preset-Format","3");
        c.setRequestProperty("X-Preset-Schema","2");
        return c;
    }
    private record Reply(int status,JSONObject data){}
    private static Reply post(String json,String token)throws IOException,JSONException{
        HttpURLConnection c=connect();
        try{
            c.setRequestMethod("POST");c.setDoOutput(true);
            if(token!=null)c.setRequestProperty("Authorization","Bearer "+token);
            c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();
            if(status!=200&&status!=201)return new Reply(status,new JSONObject());
            try(InputStream in=c.getInputStream()){
                return new Reply(status,new JSONObject(Preset.read(in,1024)));
            }
        }finally{c.disconnect();}
    }
    void change(Preset p,String action){
        if(fetching||uploading||!modern){toast(R.string.preset_retry_later);return;}
        try{
            JSONObject data=new JSONObject().put("id",p.id).put("action",action);
            boolean feature=action.equals("feature");
            if(feature)data.put("featured",!p.featured);
            upload(data.toString(),host.getString(feature?(p.featured?R.string.preset_feature_removed:R.string.preset_feature_added)
                :R.string.preset_deleted_public));
        }catch(JSONException e){ModuleLog.error("Preset action",e);toast(R.string.preset_action_failed);}
    }
    private void recordUse(Preset p){
        new Thread(()->{
            try{
                String event=new JSONObject().put("action","use").put("id",p.id)
                    .put("event",UUID.randomUUID().toString()).toString();
                Reply r=post(event,null);
                if(r.status!=200)return;
                long count=Preset.number(r.data,"uses");
                host.runOnUiThread(()->{
                    try{
                        for(String key:new String[]{COMMUNITY,FAVORITES}){
                            List<Preset> cached=items(key);
                            for(Preset entry:cached)if(entry.id==p.id&&entry.uses<count){
                                entry.uses=count;save(key,cached);break;
                            }
                        }
                        if(!host.isDestroyed())render();
                    }catch(JSONException ignored){ModuleLog.error("Community response",ignored);}
                });
            }catch(IOException|JSONException|RuntimeException ignored){ModuleLog.error("Record preset use",ignored);/* Offline use still applies the layout. */}
        },"PresetUse").start();
    }
    private void upload(String json,String successText){
        uploading=true;render();
        new Thread(()->{
            String message;boolean ok=false;
            try{
                Reply reply=post(json,CommunityKey.get(host));
                int status=reply.status;
                ModuleLog.event("Community submission","HTTP "+status);
                if(status==200||status==201){
                    ok=reply.data.optBoolean("saved")||reply.data.optBoolean("duplicate")||reply.data.has("featured");
                    if(!ok)throw new IOException();
                    message=reply.data.optBoolean("duplicate")?host.getString(R.string.preset_community_duplicate):successText;
                }else message=host.getString(switch(status){
                    case 403->R.string.preset_forbidden;
                    case 404->R.string.preset_not_found;
                    case 409->R.string.preset_conflict;
                    case 429->R.string.preset_upload_limit;
                    case 400->R.string.preset_check_upload;
                    default->R.string.preset_action_failed;
                });
            }catch(Exception e){ModuleLog.error("Community upload",e);message=host.getString(R.string.preset_upload_unknown);}
            String result=message;boolean success=ok;
            host.runOnUiThread(()->{if(host.isDestroyed())return;uploading=false;host.toast(result);if(success)sync();else render();});
        },"UploadPreset").start();
    }
    void sync(){
        if(fetching||uploading)return;
        loaded=true;fetching=true;feedError="";render();
        new Thread(()->{
            HttpURLConnection connection=null;
            String failure="";
            Preset.Feed response=null;
            try{
                String key=CommunityKey.get(host);
                if(library.getBoolean(STAR_DIRTY,false)){
                    org.json.JSONArray ids=new org.json.JSONArray();
                    for(Preset p:items(FAVORITES))if(p.id>0)ids.put(p.id);
                    Reply sync=post(new JSONObject().put("action","stars").put("ids",ids).toString(),key);
                    if(sync.status==200&&sync.data.optBoolean("saved"))library.edit().remove(STAR_DIRTY).apply();
                    else failure=host.getString(R.string.preset_stars_pending);
                }
                connection=connect();
                connection.setRequestProperty("Authorization","Bearer "+key);
                int status=connection.getResponseCode();
                ModuleLog.event("Load community presets","HTTP "+status);
                if(status==429)failure=host.getString(R.string.preset_rate_limit);
                else if(status==403)failure=host.getString(R.string.preset_blocked);
                else if(status!=200)failure=host.getString(R.string.preset_http_error,status);
                else try(InputStream in=connection.getInputStream()){
                    response=Preset.feed(Preset.read(in,Preset.CATALOG_LIMIT));
                }
            }catch(JSONException e){ModuleLog.error("Parse community presets",e);
                failure=host.getString(R.string.preset_bad_response);
            }catch(IOException|RuntimeException e){ModuleLog.error("Community request",e);
                failure=host.getString(R.string.preset_connection_failed);
            }finally{if(connection!=null)connection.disconnect();}
            String result=failure;
            Preset.Feed feed=response;
            host.runOnUiThread(()->{
                if(host.isDestroyed())return;
                fetching=false;feedError=result;
                if(feed!=null)try{
                    modern=feed.modern();ratSupported=feed.rat();settingsSupported=feed.settings();
                    admin=feed.admin();
                    if(modern&&library.contains(FAVORITES)){
                        List<Preset> stars=items(FAVORITES);
                        boolean changed=false;
                        for(int i=0;i<stars.size();i++){
                            Preset old=stars.get(i);
                            for(Preset p:feed.items())if(p.sameAs(old)){
                                if(old.id==0)changed=true;
                                stars.set(i,p);break;
                            }
                        }
                        if(changed)library.edit().putBoolean(STAR_DIRTY,true).apply();
                        save(FAVORITES,stars);
                    }
                    if(!save(COMMUNITY,feed.items()))feedError=host.getString(R.string.preset_cache_failed);
                }catch(JSONException e){ModuleLog.error("Community cache",e);feedError=host.getString(R.string.preset_cache_failed);}
                loaded=feedError.isEmpty();render();
            });
        },"PresetCatalog").start();
    }
}

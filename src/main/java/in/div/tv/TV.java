package in.div.tv;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.*;
import android.util.LruCache;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;

public class TV extends Activity {
 static final String F="Favourites",R="Recent",A="All channels",G="Gujarati",S="Search",H="Hidden channels";
 static final String[] first={F,"News","Movies","Entertainment",G,"Sports","Kids","Music",R,A};
 static final int[] accents={0xff76ecd1,0xffffbc8d,0xffc3afff,0xff91ccff};
 static final String[] themes={"Lagoon","Sunset","Iris","Glacier"};
 SharedPreferences prefs;
 ArrayList<Station> all=new ArrayList<>(),rows=new ArrayList<>();
 ArrayList<String> groups=new ArrayList<>(),favs,recent,hidden,off,sort,priority;
 HashMap<String,Station> ids=new HashMap<>();
 HashMap<String,Integer> counts=new HashMap<>();
 String group="News",query="",msg="",digits="";
 Station current,playing;
 int pos,theme;
 boolean best=true;
 boolean rail,full,hud,muted,preview,active,failed,small,paused;
 Handler handler=new Handler(Looper.getMainLooper());
 Screen screen;
 SurfaceView surface;
 FrameLayout frame;
 ExoPlayer player;
 float ratio=16f/9;
 static final Pattern SEP=Pattern.compile("[^\\p{L}\\p{M}\\p{N}]"), QUALITY=Pattern.compile("\\((\\d+p)\\)"), LOGOID=Pattern.compile("[a-zA-Z0-9_-]*"), SPLIT=Pattern.compile("\\|");
 static class Station{
  String id,name,category,url,quality,initials,logo;
  String decoded="",searchKey;
  String[] feeds,langs;
  int number;
  boolean guj;
  Station(String h,String u,int n){
   url=u;number=n;String alt=field(h,"dusk-backup");feeds=alt.isEmpty()?new String[]{u}:SPLIT.split(u+"|"+alt);logo=field(h,"dusk-logo");
   category=field(h,"group-title");if(category.equals("Undefined")||category.isEmpty())category="Other";
   String title=h.substring(h.indexOf(",")+1).trim();
   int k=title.indexOf(" (");name=k>0?title.substring(0,k):title;
   searchKey=normal(name);
   Matcher m=QUALITY.matcher(title);
   quality=m.find()?m.group(1):"";
   id=field(h,"tvg-id");if(id.isEmpty())id=name;
   langs=field(h,"dusk-languages").split(";");guj=Arrays.asList(langs).contains(G);
   String[] words=name.split(" ",2);
   initials=(words.length>1?words[0].substring(0,1)+words[1].trim().substring(0,1):name.substring(0,Math.min(2,name.length()))).toUpperCase(Locale.ROOT);
  }
  static String field(String h,String key){
   int i=h.indexOf(key+"=\"");if(i<0)return "";
   i+=key.length()+2;return h.substring(i,h.indexOf('"',i));
  }
 }
 ArrayList<String> read(String k){
  String v=prefs.getString(k,"");
  return new ArrayList<>(v.isEmpty()?Collections.emptyList():Arrays.asList(v.split("\\|")));
 }
 void write(String k,List<String> v){prefs.edit().putString(k,TextUtils.join("|",v)).apply();}
 public void onCreate(Bundle b){
  super.onCreate(b);prefs=getSharedPreferences("dusk",0);
  favs=read("stars");recent=read("recent");hidden=read("hidden");off=read("off");sort=read("groups");priority=read("priority");
  best=prefs.getBoolean("best",true);theme=prefs.getInt("theme",0);preview=prefs.getBoolean("preview",true);muted=prefs.getBoolean("mute",true);small=prefs.getBoolean("small",false);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
  surface=new SurfaceView(this);frame.addView(surface,new FrameLayout.LayoutParams(1,1));
  screen=new Screen();frame.addView(screen);setContentView(frame);
  frame.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,or,ob)->resize());
  if(!prefs.contains("languages"))languages.addAll(Arrays.asList("Gujarati","Hindi","English"));else languages.addAll(read("languages"));
  directory();
  if(LANG.equals(getIntent().getAction())&&b==null)handler.post(this::showLanguages);
  for(String s:first)if(!sort.contains(s))sort.add(s);
  for(Station st:all)if(!sort.contains(st.category))sort.add(st.category);
  group=prefs.getString("start","News");
  if(group.equals("Last used"))group=prefs.getString("lastGroup","News");
  rebuild(prefs.getString("start","News").equals("Last used")?prefs.getString("last",""):null);
 }
 void resize(){
  if(frame.getWidth()==0)return;
  float sx=frame.getWidth()/1280f,sy=frame.getHeight()/720f;
  float w=(full?1280:544)*sx,h=(full?720:306)*sy;
  int dw=Math.round(Math.min(w,h*ratio)),dh=Math.round(Math.min(h,w/ratio));
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.max(1,dw),Math.max(1,dh));
  lp.leftMargin=Math.round((full?0:688)*sx+(w-dw)/2);lp.topMargin=Math.round((full?0:128)*sy+(h-dh)/2);
  surface.setLayoutParams(lp);
 }
 static final String LANG="in.div.tv.LANGUAGES";
 final LinkedHashSet<String> languages=new LinkedHashSet<>();
 boolean accepts(Station st){
  if(languages.isEmpty())return true;
  for(String l:st.langs)if(languages.contains(l))return true;
  return false;
 }
 void showLanguages(){
  if(full)browse();
  String key=current==null?null:current.id;
  TreeSet<String> sorted=new TreeSet<>();
  for(Station st:all)Collections.addAll(sorted,st.langs);
  ArrayList<String> options=new ArrayList<>(Arrays.asList("Gujarati","Hindi","English"));
  sorted.removeAll(options);options.addAll(sorted);
  boolean[] checked=new boolean[options.size()];
  for(int i=0;i<checked.length;i++)checked[i]=languages.isEmpty()||languages.contains(options.get(i));
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Languages   /   Right to apply")
    .setMultiChoiceItems(options.toArray(new String[0]),checked,(d,i,on)->checked[i]=on)
    .setPositiveButton("Apply",null)
    .setNeutralButton("All languages",(d,i)->{languages.clear();applyLanguages(key);})
    .setNegativeButton("Cancel",null).create();
  dialog.show();dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff101a2b));
  dialog.getButton(-1).setOnClickListener(v->{
   LinkedHashSet<String> chosen=new LinkedHashSet<>();
   for(int i=0;i<checked.length;i++)if(checked[i])chosen.add(options.get(i));
   if(chosen.isEmpty()){toast("Choose at least one language");return;}
   languages.clear();if(chosen.size()<options.size())languages.addAll(chosen);
   dialog.dismiss();applyLanguages(key);
  });
  dialog.getListView().setOnKeyListener((view,k,e)->{
   if(k==KeyEvent.KEYCODE_DPAD_RIGHT){dialog.getButton(-1).requestFocus();return true;}
   return false;
  });
  dialog.getListView().requestFocus();
 }
 void applyLanguages(String key){
  write("languages",new ArrayList<>(languages));rail=false;
  if(group.equals(S))group=A;
  rebuild(key);toast(languages.isEmpty()?"All languages":TextUtils.join(" · ",languages));
 }
 protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);if(LANG.equals(intent.getAction()))handler.post(this::showLanguages);
 }
 void count(String s){counts.put(s,counts.getOrDefault(s,0)+1);}
 void rebuild(String id){
  counts.clear();groups.clear();groups.add(S);
  HashSet<String> blocked=new HashSet<>(hidden);
  for(Station st:all){
   if(!accepts(st))continue;
   if(blocked.contains(st.id)){count(H);continue;}
   count(A);count(st.category);if(st.guj)count(G);
   if(favs.contains(st.id))count(F);if(recent.contains(st.id))count(R);
  }
  for(String s:sort)if(!off.contains(s)&&(counts.containsKey(s)||s.equals(F)||s.equals(R)||s.equals(A)))groups.add(s);
  if(counts.containsKey(H))groups.add(H);
  if(!groups.contains(group))group=A;
  if(group.equals(S)&&query.isEmpty())group=A;
  String needle=normal(query);
  rows.clear();pos=0;
  if(group.equals(F)||group.equals(R)){
   for(String key:group.equals(F)?favs:recent)if(ids.containsKey(key)&&accepts(ids.get(key))&&!blocked.contains(key))rows.add(ids.get(key));
  }else{
   for(Station st:all){
    if(!accepts(st))continue;
    boolean hide=blocked.contains(st.id);
    if(group.equals(H)?hide:!hide&&(group.equals(A)||st.category.equals(group)||group.equals(G)&&st.guj||group.equals(S)&&st.searchKey.contains(needle)))rows.add(st);
   }
   for(int i=priority.size()-1;i>=0;i--){Station s=ids.get(priority.get(i));if(rows.remove(s))rows.add(0,s);}
  }
  if(!group.equals(F)&&!group.equals(R)&&!group.equals(S)&&!group.equals(H)){
   ArrayList<String> custom=read("order:"+group);
   if(!custom.isEmpty()){
    HashMap<String,Integer> order=new HashMap<>();
    for(int i=0;i<custom.size();i++)order.put(custom.get(i),i);
    rows.sort(Comparator.comparingInt(t->order.getOrDefault(t.id,Integer.MAX_VALUE)));
   }
  }
  if(id!=null)pos=Math.max(0,rows.indexOf(ids.get(id)));
  current=rows.isEmpty()?null:rows.get(pos);
  if(!group.equals(S)&&!group.equals(H))prefs.edit().putString("lastGroup",group).apply();
  cursor=groups.indexOf(group);
  select(false);
 }
 int cursor;
 Runnable tune=()->play(false),hideHud=()->{hud=false;screen.invalidate();};
 void select(boolean now){
  handler.removeCallbacks(tune);
  current=rows.isEmpty()?null:rows.get(pos);
  if(active&&current!=null&&(full||preview)&&!group.equals(H)){
   if(now)play(false);else if(playing!=current)handler.postDelayed(tune,full?200:450);
  }
  if(current==null||group.equals(H)||(!full&&!preview)){
   failed=false;msg="";paused=false;
   if(player!=null)player.stop();playing=null;
  }
  screen.invalidate();
 }
 protected void onResume(){super.onResume();active=true;Epg.maybeAutoRefresh(this,all,()->screen.invalidate());handleReminder(getIntent());select(true);if(full)showHud();}
 void handleReminder(Intent in){
  if(in==null||!in.hasExtra("remind_id"))return;
  final String id=in.getStringExtra("remind_id"),ch=in.getStringExtra("remind_ch"),t=in.getStringExtra("remind_t");
  final boolean auto=in.getBooleanExtra("remind_auto",false);
  in.removeExtra("remind_id");
  Runnable switchTo=()->{
   Station st=ids.get(id);if(st==null)return;
   group=st.category;rebuild(id);full=true;select(true);showHud();
  };
  if(auto){switchTo.run();toast("Switched: "+t+" ("+ch+")");return;}
  new AlertDialog.Builder(this).setTitle("Programme Reminder")
   .setMessage(t+"\n"+ch)
   .setPositiveButton("Switch now",(d,w)->switchTo.run())
   .setNegativeButton("Dismiss",null).show();
 }
 protected void onPause(){
  handler.removeCallbacks(longPress);down=false;
  active=false;handler.removeCallbacks(tune);handler.removeCallbacks(hideHud);
  if(player!=null){player.release();player=null;}playing=null;
  super.onPause();
 }
 protected void onDestroy(){io.shutdownNow();handler.removeCallbacksAndMessages(null);super.onDestroy();}
 void remember(){
  if(playing==null||!full)return;
  recent.remove(playing.id);recent.add(0,playing.id);if(recent.size()>30)recent.remove(30);write("recent",recent);
  prefs.edit().putString("last",playing.id).apply();
 }
 void applyQuality(){
  if(player==null)return;
  player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
   .clearOverridesOfType(C.TRACK_TYPE_VIDEO).setMaxVideoSize(1920,1080)
   .setForceHighestSupportedBitrate(best).build());
 }
 void highest(Tracks tracks){
  if(!best||player==null||playing==null)return;
  Tracks.Group choice=null;
  int which=-1,h=-1,w=-1,rate=-1;
  for(Tracks.Group g:tracks.getGroups()){
   if(g.getType()!=C.TRACK_TYPE_VIDEO)continue;
   for(int i=0;i<g.length;i++){
    Format f=g.getTrackFormat(i);
    if(!g.isTrackSupported(i)||f.height<1||f.height>1080||f.width>1920)continue;
    if(f.height>h || (f.height==h && (f.width>w || f.width==w&&f.bitrate>rate))){
     choice=g;which=i;h=f.height;w=f.width;rate=f.bitrate;
    }
   }
  }
  if(choice!=null&&!choice.isTrackSelected(which)){
   TrackSelectionOverride pick=new TrackSelectionOverride(choice.getMediaTrackGroup(),which);
   if(!player.getTrackSelectionParameters().overrides.containsValue(pick))
    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setOverrideForType(pick).build());
  }
 }
 void play(boolean retry){
  if(!active||current==null)return;
  if(player==null){
   player=new ExoPlayer.Builder(this).setLoadControl(new DefaultLoadControl.Builder().setBufferDurationsMs(4000,15000,900,1800).build()).build();
   player.setVideoSurfaceView(surface);
   player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).build(),true);
   applyQuality();
   player.addListener(new Player.Listener(){
    public void onTracksChanged(Tracks tracks){highest(tracks);}
    public void onVideoSizeChanged(VideoSize size){if(playing!=null&&size.height>0){playing.decoded=size.height+"p";screen.invalidate();}if(size.height>0&&size.width>0){ratio=size.width*size.pixelWidthHeightRatio/size.height;resize();}}
    public void onPlaybackStateChanged(int state){
     if(playing==null)return;
     if(state==Player.STATE_READY){msg="";failed=false;remember();}
     if(state==Player.STATE_BUFFERING)msg="Connecting…";
     if(state==Player.STATE_ENDED)nextSource();
     screen.invalidate();
    }
    public void onPlayerError(PlaybackException e){nextSource();}
   });
  }
  player.setVolume(full||!muted?1:0);
  if(playing==current&&!retry){if(full&&!failed&&player.getPlaybackState()==Player.STATE_READY)remember();return;}
  failed=false;paused=false;playing=current;source=0;msg="Connecting…";
  try{
   player.setMediaItem(new MediaItem.Builder().setUri(current.url).setMimeType(MimeTypes.APPLICATION_M3U8).build());applyQuality();player.prepare();player.play();
  }catch(Exception ex){msg="Stream unavailable";failed=true;}
  screen.invalidate();
 }
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 void showHud(){handler.removeCallbacks(hideHud);hud=true;handler.postDelayed(hideHud,3200);screen.invalidate();}
 void watch(){
  if(current==null||group.equals(H))return;
  full=true;rail=false;handler.removeCallbacks(tune);resize();play(failed);showHud();
 }
 void browse(){
  full=false;hud=false;rail=false;resize();if(player!=null)player.setVolume(muted?0:1);
  if(player!=null&&paused){paused=false;player.play();}
  if(group.equals(R))rebuild(current==null?null:current.id);else select(false);
 }

 void star(){
  if(current==null||group.equals(H))return;
  boolean add=!favs.remove(current.id);if(add)favs.add(0,current.id);write("stars",favs);
  toast(add?"Added to favourites":"Removed from favourites");
  if(group.equals(F)&&!add&&full){browse();if(current==null){rebuild(null);return;}}
  if(!full)rebuild(current==null?null:current.id);else{counts.put(F,counts.getOrDefault(F,0)+(add?1:-1));showHud();}
 }
 void change(int delta){
  if(rows.isEmpty())return;
  pos=Math.floorMod(pos+delta,rows.size());select(false);if(full)showHud();
 }
 void switchTo(String s){
  if(s.equals(S)){search();return;}
  group=s;rail=false;rebuild(null);if(rows.isEmpty())rail=true;
 }
 static String normal(String s){
  return SEP.matcher(s.toLowerCase(Locale.ROOT).replace("&","and").replace("+","plus")).replaceAll("");
 }
 void findChannel(String input){
  String q=normal(input);
  if((languages.isEmpty()||languages.contains("Hindi"))&&q.matches("(sony)?s[au]b(tv)?(hd)?|सोनीसब|सबटीवी")){
   cursor=groups.indexOf(group);screen.invalidate();
   menu("Sony SAB  ·  Shows only",Arrays.asList("Official Sony SAB on YouTube","Sony LIV   /   episodes","Back to search"),i->{
    if(i==2){search();return;}
    String uri=i==0?"https://www.youtube.com/channel/UC6-F5tO8uklgE9Zy8IvbdFw":"https://www.sonyliv.com/custompage/sony-sab-463";
    Intent open=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(uri));
    if(i==0)open.setPackage("com.amazon.firetv.youtube");
    try{startActivity(open);}
    catch(Exception ex){
     try{startActivity(open.setPackage(null));}catch(Exception no){toast(i==0?"Open YouTube and search Sony SAB":"Install Sony LIV or a web browser");}
    }
   });return;
  }
  query=input.trim();group=q.isEmpty()?A:S;rail=false;rebuild(null);
 }
 int source;
 void nextSource(){
  if(playing==null||current!=playing||!active||player==null)return;
  if(source+1>=playing.feeds.length){failed=true;msg="Stream unavailable";screen.invalidate();return;}
  source++;
  Station expected=playing;
  handler.post(()->{
   if(playing!=expected||current!=expected||!active||player==null)return;
   failed=false;msg="Trying backup…";screen.invalidate();
   try{player.setMediaItem(new MediaItem.Builder().setUri(expected.feeds[source]).setMimeType(MimeTypes.APPLICATION_M3U8).build());applyQuality();player.prepare();player.play();}
   catch(Exception ex){nextSource();}
  });
 }
 static final int BUNDLED=201;
 static final String feed="https://raw.githubusercontent.com/Divy1726/dusk-tv/main/src/main/assets/india.m3u";
 static int version(String h){
  if(h==null||!h.matches("#EXTM3U dusk-version=[0-9]{3,9}"))return 0;
  return Integer.parseInt(h.substring(h.indexOf('=')+1));
 }
 int load(InputStream in,boolean apply)throws Exception{
  ArrayList<Station> stations=new ArrayList<>();HashMap<String,Station> map=new HashMap<>();
  HashSet<String> sources=new HashSet<>(),titles=new HashSet<>();
  int rev;
  try(BufferedReader br=new BufferedReader(new InputStreamReader(in,"UTF-8"))){
   rev=version(br.readLine());if(rev<BUNDLED)throw new IOException();
   String h;while((h=br.readLine())!=null){
    String url=br.readLine();
    if(!h.startsWith("#EXTINF:")||url==null||stations.size()>4000)throw new IOException();
    Station st=new Station(h,url,stations.size()+1);
    if(st.name.isEmpty()||!titles.add(st.searchKey)||map.put(st.id,st)!=null||!LOGOID.matcher(st.logo).matches())throw new IOException();
    for(String u:st.feeds){
     if(apply)continue;
     java.net.URI uri=new java.net.URI(u);
     if(!(u.startsWith("https://")||u.startsWith("http://"))||uri.getHost()==null||uri.getUserInfo()!=null||!sources.add(u))throw new IOException();
    }
    stations.add(st);
   }
  }
  if(stations.size()<100)throw new IOException();
  if(apply){all=stations;ids=map;}
  return rev;
 }
 void directory(){
  File local=new File(getFilesDir(),"channels-v2");
  int rev=0;
  try{rev=load(new FileInputStream(local),true);}catch(Exception ignored){}
  if(rev==0)try{rev=load(getAssets().open("india.m3u"),true);}catch(Exception ex){toast("Could not read playlist");}
  long age=System.currentTimeMillis()-prefs.getLong("checked",0);
  if(prefs.getBoolean("autoList",true)&&(age<0||age>86400000))update(rev);
 }
 void update(int rev){
  new Thread(()->{
   java.net.HttpURLConnection conn=null;
   try{
    conn=(java.net.HttpURLConnection)new java.net.URL(feed).openConnection();
    conn.setConnectTimeout(8000);conn.setReadTimeout(12000);conn.setInstanceFollowRedirects(false);
    if(conn.getResponseCode()!=200)return;
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    try(InputStream in=conn.getInputStream()){
     byte[] buf=new byte[8192];int n;
     while((n=in.read(buf))!=-1){if(out.size()+n>2097152)throw new IOException();out.write(buf,0,n);}
    }
    byte[] bytes=out.toByteArray();
    if(load(new ByteArrayInputStream(bytes),false)>rev&&prefs.getBoolean("autoList",true)){
     android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"channels-v2"));
     FileOutputStream file=f.startWrite();
     try{file.write(bytes);f.finishWrite(file);}catch(Exception e){f.failWrite(file);throw e;}
     handler.post(()->{if(active)toast("New channels ready on next app start");});
    }
    prefs.edit().putLong("checked",System.currentTimeMillis()).apply();
   }catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}
  }).start();
 }
 void search(){
  EditText input=new EditText(this);input.setHint("Channel name");input.setSingleLine();input.setText(query);input.selectAll();
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Find a channel").setView(input)
   .setPositiveButton("Search",(x,i)->{findChannel(input.getText().toString());})
   .setNegativeButton("Cancel",null).create();
  input.setOnEditorActionListener((v,a,e)->{d.getButton(-1).performClick();return true;});
  d.setOnCancelListener(x->{cursor=groups.indexOf(group);screen.invalidate();});
  d.show();input.requestFocus();
 }
 interface Choice{void pick(int i);}
 void menu(String title,List<String> items,Choice action){
  ListView list=new ListView(this);
  list.setDividerHeight(0);list.setPadding(18,12,18,18);
  list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,items){
   public View getView(int i,View old,ViewGroup p){
    TextView v=(TextView)super.getView(i,old,p);
    v.setTextSize(17);v.setTextColor(Color.WHITE);v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);
    return v;
   }
  });
  android.graphics.drawable.GradientDrawable selector=new android.graphics.drawable.GradientDrawable();
  selector.setColor(0xff30465b);selector.setCornerRadius(18);list.setSelector(selector);
  TextView top=new TextView(this);top.setText(title);top.setTextSize(20);top.setTextColor(accents[theme]);top.setPadding(44,30,40,12);top.setSingleLine(true);top.setEllipsize(TextUtils.TruncateAt.END);
  LinearLayout wrapper=new LinearLayout(this);wrapper.setOrientation(LinearLayout.VERTICAL);wrapper.addView(top);wrapper.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(wrapper);
  list.setOnItemClickListener((v,b,i,l)->{d.dismiss();action.pick(i);});
  d.show();Window w=d.getWindow();w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff101a2b));w.setGravity(Gravity.RIGHT);
  w.setLayout((int)(frame.getWidth()*.39),-1);w.setDimAmount(.48f);list.requestFocus();list.setSelection(0);
 }
 void epgSheet(){
  ArrayList<String> rows=new ArrayList<>();
  boolean on=Epg.enabled(this);
  rows.add((on?"Disable":"Enable")+" EPG guide");
  rows.add("Refresh EPG now   ("+Epg.cacheSize(this)+" · "+Epg.lastUpdated(this)+")");
  if(current!=null&&on)rows.add("Schedule: "+current.name);
  if(on&&!favs.isEmpty())rows.add("Favourites guide");
  rows.add("Clear EPG cache");
  menu("EPG · "+Epg.lastStatus,rows,i->{
   int idx=0;
   if(i==idx++){Epg.setEnabled(this,!on);if(!on)Epg.refresh(this,all,()->screen.invalidate());screen.invalidate();return;}
   if(i==idx++){Epg.setEnabled(this,true);toast("Refreshing EPG…");Epg.refresh(this,all,()->{toast(Epg.lastStatus);screen.invalidate();});return;}
   if(current!=null&&on&&i==idx++){showChannelGuide(current);return;}
   if(on&&!favs.isEmpty()&&i==idx++){showFavsGuide();return;}
   Epg.clearCache(this);toast("EPG cache cleared");screen.invalidate();
  });
 }
 void showChannelGuide(Station st){
  ArrayList<Epg.Prog> list=Epg.upcoming(st.id,20);
  if(list.isEmpty()){toast("No EPG data for "+st.name);return;}
  java.text.SimpleDateFormat tf=new java.text.SimpleDateFormat("HH:mm",Locale.ROOT);
  ArrayList<String> labels=new ArrayList<>();
  for(Epg.Prog p:list)labels.add(tf.format(new Date(p.start))+"  ·  "+p.title);
  menu(st.name,labels,i->{
   Epg.Prog p=list.get(i);
   if(p.start<=System.currentTimeMillis()){toast("Already airing");return;}
   menu("Remind: "+p.title,Arrays.asList("Remind me (dialog)","Remind + Auto-switch"),w->{
    Epg.addReminder(this,new Epg.Reminder(st.id,st.name,p.title,p.start,w==1));
    toast("Reminder set for "+tf.format(new Date(p.start)));
   });
  });
 }
 void showFavsGuide(){
  ArrayList<String> labels=new ArrayList<>();ArrayList<Station> sts=new ArrayList<>();
  for(String fid:favs){
   Station s=ids.get(fid);if(s==null)continue;
   Epg.Prog[] nn=Epg.nowNext(s.id);
   String info=nn!=null&&nn[0]!=null?nn[0].title:"No guide data";
   labels.add(s.name+"   ·   "+info);sts.add(s);
  }
  if(sts.isEmpty()){toast("Add favourites first");return;}
  menu("Favourites Guide",labels,i->showChannelGuide(sts.get(i)));
 }
 void moveRow(String key,int target){
  rows.add(target,rows.remove(pos));
  ArrayList<String> ordered=new ArrayList<>();
  for(Station st:rows)ordered.add(st.id);
  write("order:"+group,ordered);rebuild(key);
 }
 void customize(){
  if(full)browse();
  String key=current==null?"":current.id;
  boolean cat=rail&&cursor>=0;
  String target=cat?groups.get(cursor):group;
  ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
  class Entry{void put(String s,Runnable r){labels.add(s);actions.add(r);}}
  Entry m=new Entry();
  m.put("Languages   /   "+(languages.isEmpty()?"All":TextUtils.join(", ",languages)),this::showLanguages);
  if(!cat&&current!=null){
   if(group.equals(H))m.put("Restore channel",()->{hidden.remove(key);write("hidden",hidden);rebuild(null);});
   else{
    m.put(favs.contains(key)?"Remove favourite":"Add favourite",this::star);
    if(!group.equals(F)&&!group.equals(R)&&!group.equals(S)){
     m.put("Move channel up",()->moveRow(key,Math.max(0,pos-1)));
     m.put("Move channel down",()->moveRow(key,Math.min(rows.size()-1,pos+1)));
    }
    m.put("Pin channel to top",()->{
     if(!group.equals(F)&&!group.equals(R)&&!group.equals(S)){moveRow(key,0);return;}
     ArrayList<String> order=group.equals(F)?favs:group.equals(R)?recent:priority;
     order.remove(key);order.add(0,key);write(group.equals(F)?"stars":group.equals(R)?"recent":"priority",order);rebuild(key);
    });
    m.put("Hide channel",()->{hidden.add(key);write("hidden",hidden);rebuild(null);});
   }
  }
  m.put("Find a channel",this::search);
  m.put("EPG guide   /   "+(Epg.enabled(this)?Epg.lastStatus:"Off"),this::epgSheet);
  if(languages.isEmpty()||languages.contains("Hindi"))m.put("Sony SAB   /   Shows",()->findChannel("sony sab"));
  m.put("Channel updates   /   "+(prefs.getBoolean("autoList",true)?"Auto":"Off"),()->{
   boolean enable=!prefs.getBoolean("autoList",true);prefs.edit().putBoolean("autoList",enable).remove("checked").apply();toast(enable?"Daily checks on next start":"Channel updates off");
  });
  if(sort.contains(target)){
   m.put("Move "+target+" to top",()->{sort.remove(target);sort.add(0,target);write("groups",sort);rebuild(key);cursor=groups.indexOf(target);});
   m.put("Move "+target+" down",()->{
    int j=groups.indexOf(target);
    if(j+1<groups.size()&&sort.contains(groups.get(j+1)))Collections.swap(sort,sort.indexOf(target),sort.indexOf(groups.get(j+1)));
    write("groups",sort);rebuild(key);cursor=groups.indexOf(target);
   });
   if(!target.equals(A))m.put("Hide "+target+" group",()->{off.add(target);write("off",off);rebuild(key);});
  }
  if(!off.isEmpty())m.put("Restore hidden groups",()->{off.clear();write("off",off);rebuild(key);});
  m.put("Quality   /   "+(best?"Max":"Auto"),()->{best=!best;prefs.edit().putBoolean("best",best).apply();applyQuality();if(best&&player!=null)highest(player.getCurrentTracks());toast(best?"Maximum quality":"Adaptive quality");screen.invalidate();});
  m.put("Theme   /   "+themes[theme],()->menu("Colour theme",Arrays.asList(themes),i->{theme=i;prefs.edit().putInt("theme",i).apply();screen.invalidate();}));
  m.put("Start on   /   "+prefs.getString("start","News"),()->{
   ArrayList<String> opts=new ArrayList<>(groups);opts.remove(S);opts.remove(H);opts.add(0,"Last used");
   menu("Open Dusk TV on",opts,i->{prefs.edit().putString("start",opts.get(i)).apply();toast("Start on "+opts.get(i));});
  });
  m.put("Preview   /   "+(preview?"On":"Off"),()->{preview=!preview;prefs.edit().putBoolean("preview",preview).apply();select(true);});
  m.put("Preview audio   /   "+(muted?"Off":"On"),()->{muted=!muted;prefs.edit().putBoolean("mute",muted).apply();if(player!=null)player.setVolume(muted?0:1);screen.invalidate();});
  m.put("Rows   /   "+(small?"Compact":"Comfortable"),()->{small=!small;prefs.edit().putBoolean("small",small).apply();screen.invalidate();});
  m.put("Clear recent channels",()->{recent.clear();write("recent",recent);rebuild(key);});
  m.put("Reset order and visibility",()->menu("Keep your favourites?",Arrays.asList("Cancel","Reset layout, keep favourites"),i->{
   if(i==1){for(String k:prefs.getAll().keySet())if(k.startsWith("order:"))prefs.edit().remove(k).apply();prefs.edit().remove("groups").remove("off").remove("priority").remove("hidden").remove("start").apply();recreate();}
  }));
  menu(cat?target:current==null?"Dusk TV":current.name,labels,i->actions.get(i).run());
 }
 boolean held,down;
 boolean isOk(int k){return k==23||k==66||k==96||k==160;}
 void triggerHold(){if(!down||held)return;handler.removeCallbacks(longPress);held=true;if(!rail&&current!=null)star();else customize();}
 Runnable longPress=this::triggerHold;
 public boolean onKeyDown(int k,KeyEvent e){
  if(isOk(k)){
   if(e.getRepeatCount()==0){held=false;down=true;handler.postDelayed(longPress,450);}
   else if(e.isLongPress())triggerHold();
   return true;
  }
  if(k==82||k==165){if(e.getRepeatCount()==0)customize();return true;}
  if(k==84){if(full)browse();search();return true;}
  if(k==19||k==20||k==166||k==167){
   int d=(k==19||k==166)?-1:1;
   if(rail){cursor=Math.floorMod(cursor+d,groups.size());screen.invalidate();}
   else change(d);
   return true;
  }
  if(k==21||k==22){
   if(e.getRepeatCount()>0)return true;
   if(full){if(k==21)browse();else customize();}
   else if(rail){if(k==22)switchTo(groups.get(cursor));}
   else if(k==21){rail=true;cursor=groups.indexOf(group);screen.invalidate();}
   else if(current!=null)watch();
   return true;
  }
  if(k==85||k==126||k==127){
   if(!full)watch();else if(player!=null){paused=!paused;player.setPlayWhenReady(!paused);showHud();}return true;
  }
  return super.onKeyDown(k,e);
 }
 public boolean onKeyUp(int k,KeyEvent e){
  if(isOk(k)){
   handler.removeCallbacks(longPress);boolean click=down&&!held&&!e.isCanceled();down=false;
   if(click){
    if(full){if(failed)play(true);showHud();}
    else if(rail)switchTo(groups.get(cursor));else if(group.equals(H))customize();else watch();
   }return true;
  }return super.onKeyUp(k,e);
 }
 public void onBackPressed(){
  if(full)browse();
  else if(rail){rail=false;cursor=groups.indexOf(group);screen.invalidate();}
  else if(group.equals(S))switchTo(A);
  else finish();
 }

 final LruCache<String,Bitmap> logos=new LruCache<>(64);
 final HashSet<String> pending=new HashSet<>();
 final ExecutorService io=Executors.newSingleThreadExecutor();
 Bitmap imageFor(Station s){
  if(s.logo.isEmpty())return null;
  String id=s.logo;
  Bitmap cached=logos.get(id);
  if(cached==null && pending.add(id)){
   io.execute(()->{
    Bitmap decoded=null;
    try(InputStream input=getAssets().open("logos/"+id+".webp")){
     decoded=BitmapFactory.decodeStream(input);
    }catch(IOException ignored){}
    Bitmap img=decoded;
    handler.post(()->{
     if(isDestroyed())return;
     if(img==null)s.logo="";else logos.put(id,img);
     pending.remove(id);
     screen.postInvalidateOnAnimation();
    });
   });
  }
  return cached;
 }
 class Screen extends View{
  final Paint art=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  final RectF target=new RectF();
  void logo(Bitmap b,float x,float y,float width,float height){
   float scale=Math.min(width/b.getWidth(),height/b.getHeight())/2;
   float dx=b.getWidth()*scale,dy=b.getHeight()*scale;
   target.set(x-dx,y-dy,x+dx,y+dy);cv.drawBitmap(b,null,target,art);
  }
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
  final int white=0xfff2f6fd,soft=0xffafbed0,dim=0xff879aae,ink=0xff08161c;
  final Typeface medium=Typeface.create("sans-serif-medium",0),normal=Typeface.create("sans-serif",0);
  Canvas cv;int accent;
  final Runnable clock=()->invalidate();
  Screen(){super(TV.this);}
  void box(float x,float y,float w,float h,float r,int color){
   p.setColor(color);cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
  }
  void text(String s,float x,float y,float size,int col,boolean bold,float max){
   p.setColor(col);p.setTypeface(bold?medium:normal);p.setTextSize(size);
   if(p.measureText(s)>max){int n=p.breakText(s,true,Math.max(0,max-p.measureText("…")),null);s=s.substring(0,n)+"…";}
   cv.drawText(s,x,y,p);
  }
  void t(String s,float x,float y,float size,int col){text(s,x,y,size,col,false,990);}
  void right(String s,float x,float y,float size,int col){
   p.setTypeface(normal);p.setTextSize(size);t(s,x-p.measureText(s),y,size,col);
  }
  void dot(float x,float y,float r,int color){p.setColor(color);cv.drawCircle(x,y,r,p);}
  void mark(float x,float y){
   p.setColor(accent);cv.drawArc(x,y-15,x+32,y+17,180,180,true,p);
   box(x-2,y+4,36,3,1.5f,accent);box(x+4,y+10,24,2,1,accent);
  }
  void starIcon(float x,float y,float radius,int col){
   Path path=new Path();
   for(int j=0;j<10;j++){double a=Math.PI*j/5-Math.PI/2,r=j%2==0?radius:radius*.48;
    float u=x+(float)(Math.cos(a)*r),v=y+(float)(Math.sin(a)*r);
    if(j==0)path.moveTo(u,v);else path.lineTo(u,v);
   }path.close();p.setColor(col);cv.drawPath(path,p);
  }
  void icon(String s,int y,int color){
   if(s.equals(F)){starIcon(60,y,11,color);return;}
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(color);
   if(s.equals(S)){cv.drawCircle(58,y-2,6.5f,p);cv.drawLine(63,y+3,69,y+9,p);}
   else if(s.equals("Music")){cv.drawLine(57,y+4,57,y-7,p);cv.drawLine(57,y-7,68,y-9,p);cv.drawLine(68,y-9,68,y+2,p);p.setStyle(Paint.Style.FILL);dot(54,y+5,4,color);dot(65,y+3,4,color);}
   else if(s.equals("News")){cv.drawRoundRect(50,y-7,70,y+7,2,2,p);cv.drawLine(54,y-2,66,y-2,p);cv.drawLine(54,y+2,62,y+2,p);}
   else if(s.equals("Movies")||s.equals("Entertainment")){cv.drawRoundRect(50,y-7,70,y+7,2,2,p);Path a=new Path();a.moveTo(58,y-4);a.lineTo(64,y);a.lineTo(58,y+4);a.close();p.setStyle(Paint.Style.FILL);cv.drawPath(a,p);}
   else if(s.equals(A)){for(int j=0;j<4;j++){int x=51+(j%2)*11,t=y-9+(j/2)*11;cv.drawRoundRect(x,t,x+7,t+7,1,1,p);}}
   else{cv.drawCircle(60,y,9,p);if(s.equals(R)){cv.drawLine(60,y-6,60,y,p);cv.drawLine(60,y,65,y+3,p);}else{cv.drawOval(56,y-9,64,y+9,p);cv.drawLine(51,y,69,y,p);}}
   p.setStyle(Paint.Style.FILL);
  }
  void gradient(float y,float end,int a,int b){
   p.setShader(new LinearGradient(0,y,0,end,a,b,Shader.TileMode.CLAMP));cv.drawRect(0,y,1280,end,p);p.setShader(null);
  }
  void status(boolean big){
   float x=big?640:960,y=big?360:281;
   String line=failed?"Stream unavailable":paused?"Paused":msg;
   if(!big&&(current==null||group.equals(H)||!preview))line=group.equals(H)?"Hidden channel":current==null?"Choose a channel":"Press OK to watch";
   else if(playing!=current)line="Tuning…";
   if(!line.isEmpty()){
    p.setTextAlign(Paint.Align.CENTER);box(x-126,y-25,252,50,25,0xd8111d2b);
    t(line,x,y+6,18,white);if(failed&&current==playing&&(big||preview))t("OK to retry   /   Up or down to switch",x,y+56,16,soft);p.setTextAlign(Paint.Align.LEFT);
   }
  }
  protected void onDraw(Canvas canvas){
   cv=canvas;cv.scale(getWidth()/1280f,getHeight()/720f);accent=accents[theme];
   removeCallbacks(clock);postDelayed(clock,60000-System.currentTimeMillis()%60000);
   if(full&&current!=null){
    if(hud||failed||paused||!msg.isEmpty()||playing!=current){
     gradient(448,580,0x00030a15,0xe9030a15);box(0,580,1280,140,0,0xe9030a15);
     text(group.toUpperCase(Locale.ROOT)+"   /   "+(pos+1)+" OF "+rows.size()+"   /   "+current.decoded+"   "+(best?"MAX":"AUTO"),60,582,16,accent,true,780);
     text(current.name,58,633,38,white,true,900);
     t("←   Browse      •      Hold OK   Favourite      •      Menu   Options",60,673,17,soft);
     if(favs.contains(current.id))starIcon(1184,618,20,accent);
    }status(true);return;
   }
   cv.save();
   Path hole=new Path();hole.addRoundRect(688,128,1232,434,18,18,Path.Direction.CW);
   if(current!=null&&preview&&playing==current&&msg.isEmpty()&&!failed&&!group.equals(H)){
    if(Build.VERSION.SDK_INT>=26)cv.clipOutPath(hole);else cv.clipPath(hole,Region.Op.DIFFERENCE);
   }
   gradient(0,720,0xff111d30,0xff080d17);
   p.setShader(new RadialGradient(1060,75,650,(accent&0xffffff)|0x29000000,0,Shader.TileMode.CLAMP));cv.drawRect(0,0,1280,720,p);p.setShader(null);
   box(0,0,266,720,0,0x55020914);box(266,36,1,594,0,0x19ffffff);
   mark(46,59);text("Dusk TV",91,69,28,white,true,160);
   text(group.equals(S)?"“"+query+"”":group,300,70,33,white,true,306);
   right(rows.isEmpty()?"0":(pos+1)+"  /  "+rows.size(),648,68,16,soft);
   right(android.text.format.DateFormat.getTimeFormat(TV.this).format(new Date()),1230,68,22,white);
   int start=Math.max(0,Math.min(cursor-4,groups.size()-11));
   for(int i=start;i<Math.min(start+11,groups.size());i++){
    String s=groups.get(i);boolean pick=i==cursor&&rail,on=s.equals(group);
    int y=124+(i-start)*47,col=pick?ink:on?accent:soft;
    if(pick||on)box(31,y-21,219,42,11,pick?accent:(0x21ffffff& (accent|0xff000000)));
    icon(s,y,col);text(s,83,y+6,17,col,pick||on,125);
    if(!s.equals(S))right(""+counts.getOrDefault(s,0),235,y+5,14,pick?ink:on?accent:dim);
   }
   int count=small?10:8,step=small?52:65,offset=Math.max(0,Math.min(pos-count/2,rows.size()-count));
   if(rows.isEmpty()){
    text("No channels here yet",302,170,22,white,true,355);
    t(group.equals(F)?"Hold OK on a channel to add it.":"Press left to choose a group.",302,208,17,soft);
   }
   for(int i=offset;i<Math.min(rows.size(),offset+count);i++){
    Station st=rows.get(i);boolean on=i==pos,focus=on&&!rail;
    int y=101+step*(i-offset),mid=y+(step-6)/2,fg=focus?ink:white;
    if(on)box(288,y,369,step-6,14,focus?accent:0x26ffffff);
    else box(302,y+step-3,342,1,0,0x12ffffff);
    right(""+(i+1),331,mid+5,15,focus?0xff21504f:dim);
    int shade=new int[]{0xff284763,0xff533a55,0xff23545c,0xff494273,0xff644037}[i%5];
    Bitmap badge=imageFor(st);
    if(badge!=null){
     float ht=small?39:47;
     box(341,mid-ht/2,60,ht,8,0xfff1f4f9);
     logo(badge,371,mid,54,ht-5);
    }else{
    box(353,mid-18,36,36,10,focus?ink:shade);
    p.setTextAlign(Paint.Align.CENTER);text(st.initials,371,mid+5,14,focus?accent:white,true,32);p.setTextAlign(Paint.Align.LEFT);
    }
    text(st.name,412,mid+6,18,fg,true,200);
    if(favs.contains(st.id))starIcon(632,mid,10,focus?ink:accent);
    else if(on){for(int j=0;j<4;j++){int h=new int[]{8,18,13,6}[j];box(622+j*5,mid-h/2,3,h,1,focus?ink:accent);}}
   }
   if(rows.size()>count)box(664,102+Math.round(offset*485f/(rows.size()-count)),3,23,2,0x60ffffff);
   dot(696,105,4.5f,accent);text("PREVIEW",709,110,14,accent,true,140);right(preview?(muted?"Muted":"Sound on"):"Off",1229,110,15,soft);
   box(688,128,544,306,18,0xff070d15);
   cv.restore();status(false);
   if(current!=null){
    String resolution=current==playing&&!failed&&!current.decoded.isEmpty()?current.decoded:current.quality;
    text(current.category.toUpperCase(Locale.ROOT)+(resolution.isEmpty()?"":"    /    "+resolution)+"    /    "+(best?"MAX":"AUTO"),690,474,15,accent,true,505);
    text(current.name,687,523,34,white,true,540);
    if(Epg.enabled(TV.this)){
     Epg.Prog[] nn=Epg.nowNext(current.id);
     if(nn!=null&&(nn[0]!=null||nn[1]!=null)){
      String epgLine=(nn[0]!=null?"Now: "+nn[0].title:"")+(nn[0]!=null&&nn[1]!=null?"   ·   ":"")+(nn[1]!=null?"Next: "+nn[1].title:"");
      text(epgLine,690,540,13.5f,soft,false,535);
      if(nn[0]!=null&&nn[0].stop>nn[0].start){
       float pct=Math.max(0f,Math.min(1f,(System.currentTimeMillis()-nn[0].start)/(float)(nn[0].stop-nn[0].start)));
       box(690,545,530,3,1.5f,0x28ffffff);
       box(690,545,Math.max(6,530*pct),3,1.5f,accent);
      }
     }
    }
    if(!group.equals(H)){ box(688,551,169,45,23,white);text("▶   Watch now",709,580,17,ink,true,142);
    boolean f=favs.contains(current.id);starIcon(894,573,11,f?accent:soft);
    t(f?"In favourites":"Hold OK to favourite",915,579,17,f?accent:soft); } else t("OK to restore channel",690,579,17,white);
   }
   box(40,638,1192,1,0,0x27ffffff);
   text("←   Groups",48,681,17,soft,true,160);
   text("↑ ↓   Browse",298,681,17,soft,true,162);
   text("OK   "+(rail?"Select":"Watch"),489,681,17,soft,true,165);
   text("☰   Customise",690,681,17,white,true,244);
   right("Back   /   "+(rail?"Channels":"Dusk Home"),1228,681,17,soft);
  }
 }
}
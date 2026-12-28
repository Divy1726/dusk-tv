package in.div.music;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import android.text.*;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.source.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Music extends Activity {
 static final String[] TABS={"Search","Trending","Playlists","Favourites","Recent"};
 static final String[] QUERIES={"","Top Hindi English Songs 2026","","",""};
 static final String DEFAULT_PLAYLIST="https://music.youtube.com/playlist?list=PLw7X2nTQL4BEMkcoIK2pMk423_3mQwZMH";
 static final int[] ACCENTS={0xffe2e8f0,0xff76ecd1,0xffffbc8d,0xffc3afff,0xff91ccff};
 static final String[] THEMES={"Silver","Lagoon","Sunset","Iris","Glacier"};
 static final int WARM=0xffcbd5e1, CREAM=0xfff8fafc, SOFT=0xffcbd5e1, DIM=0xff94a3b8, INK=0xff0b101d;

 static class Track {
  String id,title,artist,duration,thumb;
  Track(String id,String title,String artist,String duration,String thumb){
   this.id=id;this.title=title;this.artist=artist;this.duration=duration;this.thumb=thumb;
  }
  JSONObject toJson()throws Exception{
   return new JSONObject().put("id",id).put("t",title).put("a",artist).put("d",duration).put("u",thumb);
  }
  static Track fromJson(JSONObject o){
   return new Track(o.optString("id"),o.optString("t"),o.optString("a"),o.optString("d"),o.optString("u"));
  }
 }

 public static class PlayerService extends Service {
  static PlayerService instance;
  static Music ui;
  ExoPlayer mp;
  MediaSession session;
  AudioManager am;
  PowerManager.WakeLock wl;
  ArrayList<Track> queue=new ArrayList<>();
  int index=-1,state=PlaybackState.STATE_NONE;
  int repeatMode=0; // 0=Off, 1=All, 2=One
  boolean shuffleOn=false,autoRadio=true;
  Track current;
  Bitmap currentArt;
  String statusMsg="";
  final ExecutorService net=Executors.newSingleThreadExecutor();
  final Handler h=new Handler(Looper.getMainLooper());
  final AudioManager.OnAudioFocusChangeListener af=c->{
   if(c==AudioManager.AUDIOFOCUS_LOSS||c==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)pause();
   else if(c==AudioManager.AUDIOFOCUS_GAIN)resume();
  };

  public void onCreate(){
   super.onCreate();
   instance=this;
   am=(AudioManager)getSystemService(AUDIO_SERVICE);
   PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
   if(pm!=null)wl=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"DuskMusic:Play");
   session=new MediaSession(this,"DuskMusic");
   session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
   session.setCallback(new MediaSession.Callback(){
    public void onPlay(){resume();}
    public void onPause(){pause();}
    public void onSkipToNext(){next(1);}
    public void onSkipToPrevious(){next(-1);}
    public void onStop(){stopPlayback();}
   });
   session.setActive(true);
   if(Build.VERSION.SDK_INT>=26){
    NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    NotificationChannel ch=new NotificationChannel("dusk_music","Dusk Music",NotificationManager.IMPORTANCE_LOW);
    ch.setShowBadge(false);nm.createNotificationChannel(ch);
   }
  }
  public int onStartCommand(Intent i,int flags,int id){return START_STICKY;}
  public IBinder onBind(Intent i){return null;}
  public void onDestroy(){
   stopPlayback();
   if(session!=null){session.setActive(false);session.release();}
   net.shutdownNow();
   if(instance==this)instance=null;
   super.onDestroy();
  }

  void notifyUi(){if(ui!=null)ui.runOnUiThread(ui::redraw);}

  void updateSession(){
   if(session==null)return;
   long actions=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_STOP;
   long pos=mp!=null&&state==PlaybackState.STATE_PLAYING?mp.getCurrentPosition():0;
   session.setPlaybackState(new PlaybackState.Builder().setActions(actions).setState(state,pos,1f).build());
   if(current!=null){
    String upNext="";
    if(queue.size()>1){
     int ni=(index+1)%queue.size();
     if(ni!=index)upNext=queue.get(ni).title;
    }
    android.media.MediaMetadata.Builder mb=new android.media.MediaMetadata.Builder()
     .putString(android.media.MediaMetadata.METADATA_KEY_TITLE,current.title)
     .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST,current.artist)
     .putString(android.media.MediaMetadata.METADATA_KEY_ALBUM,upNext);
    if(mp!=null&&state==PlaybackState.STATE_PLAYING&&mp.getDuration()>0)mb.putLong(android.media.MediaMetadata.METADATA_KEY_DURATION,mp.getDuration());
    if(currentArt!=null)mb.putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART,currentArt);
    session.setMetadata(mb.build());
   }
   Notification.Builder nb=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"dusk_music"):new Notification.Builder(this);
   nb.setContentTitle(current!=null?current.title:"Dusk Music")
     .setContentText(current!=null?current.artist:"YouTube Music")
     .setSmallIcon(android.R.drawable.ic_media_play)
     .setOngoing(state==PlaybackState.STATE_PLAYING);
   if(currentArt!=null)nb.setLargeIcon(currentArt);
   startForeground(101,nb.build());
   notifyUi();
  }

  void playQueue(List<Track> list,int idx,boolean seedRadio){
   queue.clear();queue.addAll(list);
   index=Math.max(0,Math.min(idx,queue.size()-1));
   if(shuffleOn&&queue.size()>2){
    Track picked=queue.remove(index);
    Collections.shuffle(queue);
    queue.add(0,picked);
    index=0;
   }
   playCurrent(seedRadio);
  }

  void shuffleRemaining(){
   if(queue.size()<=2)return;
   Track cur=index>=0&&index<queue.size()?queue.remove(index):null;
   Collections.shuffle(queue);
   if(cur!=null){queue.add(0,cur);index=0;}
   notifyUi();
  }

  void playCurrent(boolean seedRadio){
   if(index<0||index>=queue.size())return;
   Track tr=queue.get(index);
   current=tr;currentArt=null;statusMsg="Loading…";
   state=PlaybackState.STATE_BUFFERING;
   if(mp!=null)mp.stop();
   if(ui!=null)ui.runOnUiThread(()->ui.rememberRecent(tr));
   updateSession();
   net.execute(()->{
    Bitmap art=fetchBitmap(tr.thumb);
    if(current!=tr)return;
    currentArt=art;
    h.post(this::updateSession);
    String[] res=resolveAudioUrl(tr.id);
    if(current!=tr)return;
    if(res==null){
     h.post(()->{if(current!=tr)return;statusMsg="Stream unavailable";state=PlaybackState.STATE_ERROR;updateSession();});
     return;
    }
    h.post(()->startMedia(tr,res[0],res[1]));
    if(seedRadio&&autoRadio&&queue.size()-index<=2){
     try{
      ArrayList<Track> radio=fetchRadio(tr.id);
      HashSet<String> have=new HashSet<>();
      for(Track q:queue)have.add(q.id);
      for(Track r:radio)if(have.add(r.id))queue.add(r);
     }catch(Exception ignored){}
    }
   });
  }

  void startMedia(Track tr,String url,String ua){
   if(current!=tr)return;
   try{
    if(am!=null)am.requestAudioFocus(af,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);
    if(wl!=null&&!wl.isHeld())wl.acquire(4*3600*1000L);
    if(mp!=null){mp.release();mp=null;}
    DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setUserAgent(ua).setAllowCrossProtocolRedirects(true);
    DataSource.Factory dsFactory=()->new ChunkedDataSource(http.createDataSource());
    mp=new ExoPlayer.Builder(this).setMediaSourceFactory(new DefaultMediaSourceFactory(dsFactory)).build();
    mp.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.CONTENT_TYPE_MUSIC).build(),true);
    mp.addListener(new Player.Listener(){
     public void onPlaybackStateChanged(int s){
      if(current!=tr)return;
      if(s==Player.STATE_READY){statusMsg="";state=mp.getPlayWhenReady()?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED;updateSession();}
      else if(s==Player.STATE_BUFFERING){statusMsg="Buffering…";state=PlaybackState.STATE_BUFFERING;updateSession();}
      else if(s==Player.STATE_ENDED)onTrackEnded();
     }
     public void onPlayerError(PlaybackException e){
      if(current!=tr)return;
      statusMsg="Playback error";state=PlaybackState.STATE_ERROR;updateSession();
     }
    });
    mp.setMediaItem(MediaItem.fromUri(url));
    mp.prepare();
    mp.play();
   }catch(Exception ex){
    statusMsg="Cannot play";state=PlaybackState.STATE_ERROR;updateSession();
   }
  }

  void onTrackEnded(){
   if(repeatMode==2&&mp!=null){mp.seekTo(0);mp.play();return;}
   if(index+1<queue.size()){index++;playCurrent(true);return;}
   if(repeatMode==1&&!queue.isEmpty()){index=0;playCurrent(false);return;}
   if(autoRadio&&current!=null){playCurrent(true);return;}
   state=PlaybackState.STATE_STOPPED;updateSession();
  }

  void pause(){
   if(mp!=null&&mp.isPlaying()){mp.pause();state=PlaybackState.STATE_PAUSED;statusMsg="Paused";updateSession();}
  }
  void resume(){
   if(mp!=null&&state==PlaybackState.STATE_PAUSED){
    if(am!=null)am.requestAudioFocus(af,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);
    mp.play();state=PlaybackState.STATE_PLAYING;statusMsg="";updateSession();
   }else if(current!=null&&state!=PlaybackState.STATE_PLAYING)playCurrent(true);
  }
  void toggle(){if(state==PlaybackState.STATE_PLAYING)pause();else resume();}
  void next(int d){
   if(queue.isEmpty())return;
   index=Math.floorMod(index+d,queue.size());
   playCurrent(true);
  }
  void stopPlayback(){
   if(mp!=null){mp.release();mp=null;}
   if(wl!=null&&wl.isHeld())try{wl.release();}catch(Exception ignored){}
   if(am!=null)am.abandonAudioFocus(af);
   state=PlaybackState.STATE_STOPPED;stopForeground(true);notifyUi();
  }
 }

 static class ChunkedDataSource implements DataSource {
  static final long CHUNK=512*1024;
  final HttpDataSource base;
  DataSpec spec;
  long pos,rem,total=C.LENGTH_UNSET;
  boolean opened;
  ChunkedDataSource(HttpDataSource base){this.base=base;}
  public void addTransferListener(TransferListener l){base.addTransferListener(l);}
  public android.net.Uri getUri(){return base.getUri();}
  public Map<String,List<String>> getResponseHeaders(){return base.getResponseHeaders();}
  public long open(DataSpec ds)throws IOException{
   spec=ds;pos=ds.position;rem=ds.length;total=C.LENGTH_UNSET;
   long len=openChunk();
   return rem!=C.LENGTH_UNSET?rem:(total!=C.LENGTH_UNSET?Math.max(0,total-pos):len);
  }
  long openChunk()throws IOException{
   if(opened){base.close();opened=false;}
   long ask=rem!=C.LENGTH_UNSET?Math.min(CHUNK,rem):CHUNK;
   if(total!=C.LENGTH_UNSET&&pos>=total)return 0;
   if(total!=C.LENGTH_UNSET)ask=Math.min(ask,total-pos);
   DataSpec sub=spec.buildUpon().setPosition(pos).setLength(ask).build();
   long got=base.open(sub);opened=true;
   List<String> cr=base.getResponseHeaders().get("Content-Range");
   if(cr!=null&&!cr.isEmpty()){
    String v=cr.get(0);int sl=v.indexOf('/');
    if(sl>0)try{total=Long.parseLong(v.substring(sl+1).trim());}catch(Exception ignored){}
   }
   return got;
  }
  public int read(byte[] b,int off,int len)throws IOException{
   if(len==0)return 0;
   if(rem==0||(total!=C.LENGTH_UNSET&&pos>=total))return C.RESULT_END_OF_INPUT;
   int n=base.read(b,off,len);
   if(n==C.RESULT_END_OF_INPUT){
    if(total!=C.LENGTH_UNSET&&pos>=total)return C.RESULT_END_OF_INPUT;
    if(rem!=C.LENGTH_UNSET&&rem<=0)return C.RESULT_END_OF_INPUT;
    if(openChunk()<=0)return C.RESULT_END_OF_INPUT;
    n=base.read(b,off,len);
    if(n==C.RESULT_END_OF_INPUT)return C.RESULT_END_OF_INPUT;
   }
   pos+=n;if(rem!=C.LENGTH_UNSET)rem-=n;
   return n;
  }
  public void close()throws IOException{if(opened){opened=false;base.close();}}
 }

 static String httpPost(String url,String body)throws Exception{
  return httpPost(url,body,"Mozilla/5.0");
 }
 static String httpPost(String url,String body,String ua)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
  c.setRequestMethod("POST");c.setConnectTimeout(8000);c.setReadTimeout(10000);
  c.setRequestProperty("Content-Type","application/json; charset=UTF-8");
  c.setRequestProperty("User-Agent",ua);
  c.setDoOutput(true);
  try(OutputStream os=c.getOutputStream()){os.write(body.getBytes("UTF-8"));}
  try(BufferedReader br=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
   StringBuilder sb=new StringBuilder();String line;
   while((line=br.readLine())!=null)sb.append(line);
   return sb.toString();
  }finally{c.disconnect();}
 }

 static Bitmap fetchBitmap(String u){
  if(u==null||u.isEmpty())return null;
  try{
   HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();
   c.setConnectTimeout(6000);c.setReadTimeout(8000);
   try(InputStream is=c.getInputStream()){
    Bitmap raw=BitmapFactory.decodeStream(is);
    if(raw==null)return null;
    int w=raw.getWidth(),h=raw.getHeight();
    int side=(w*3==h*4)?Math.min(w,(int)(h*0.75f)):Math.min(w,h);
    if(side<=0)return raw;
    Bitmap sq=Bitmap.createBitmap(raw,(w-side)/2,(h-side)/2,side,side);
    if(sq!=raw)raw.recycle();
    return sq;
   }
   finally{c.disconnect();}
  }catch(Exception e){return null;}
 }

 static String[] resolveAudioUrl(String vid){
  String[][] clients={
   {"IOS","20.10.4","iPhone16,2","18.3.2","com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)"},
   {"ANDROID_VR","1.60.19","Quest 3","12","com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"}
  };
  for(String[] cl:clients){
   try{
    JSONObject client=new JSONObject().put("clientName",cl[0]).put("clientVersion",cl[1]).put("deviceModel",cl[2]).put("osVersion",cl[3]);
    JSONObject req=new JSONObject().put("context",new JSONObject().put("client",client)).put("videoId",vid);
    JSONObject res=new JSONObject(httpPost("https://www.youtube.com/youtubei/v1/player?prettyPrint=false",req.toString(),cl[4]));
    JSONObject sd=res.optJSONObject("streamingData");
    if(sd==null)continue;
    JSONArray prog=sd.optJSONArray("formats");
    if(prog!=null){
     for(int i=0;i<prog.length();i++){
      JSONObject f=prog.getJSONObject(i);
      String u=f.optString("url");
      if(!u.isEmpty()&&f.optString("mimeType").startsWith("video/mp4"))return new String[]{u,cl[4]};
     }
    }
    JSONArray fmts=sd.optJSONArray("adaptiveFormats");
    if(fmts==null)continue;
    String best=null;int bestRate=0;
    for(int i=0;i<fmts.length();i++){
     JSONObject f=fmts.getJSONObject(i);
     String mime=f.optString("mimeType");
     String u=f.optString("url");
     if(u.isEmpty()||!mime.startsWith("audio/mp4"))continue;
     int br=f.optInt("bitrate",0);
     if(br>=bestRate){bestRate=br;best=u;}
    }
    if(best!=null)return new String[]{best,cl[4]};
   }catch(Exception ignored){}
  }
  return null;
 }

 static ArrayList<String> fetchSuggestions(String input)throws Exception{
  JSONObject client=new JSONObject().put("clientName","WEB_REMIX").put("clientVersion","1.20241201.01.00").put("hl","en").put("gl","IN");
  JSONObject req=new JSONObject().put("context",new JSONObject().put("client",client)).put("input",input);
  JSONObject res=new JSONObject(httpPost("https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false",req.toString()));
  ArrayList<String> out=new ArrayList<>();
  JSONArray contents=res.optJSONArray("contents");
  if(contents==null)return out;
  for(int i=0;i<contents.length();i++){
   JSONObject sec=contents.optJSONObject(i).optJSONObject("searchSuggestionsSectionRenderer");
   if(sec==null)continue;
   JSONArray items=sec.optJSONArray("contents");
   if(items==null)continue;
   for(int j=0;j<items.length();j++){
    JSONObject sr=items.optJSONObject(j).optJSONObject("searchSuggestionRenderer");
    if(sr==null)continue;
    StringBuilder sb=new StringBuilder();
    JSONArray runs=sr.optJSONObject("suggestion")!=null?sr.optJSONObject("suggestion").optJSONArray("runs"):null;
    if(runs!=null)for(int k=0;k<runs.length();k++)sb.append(runs.optJSONObject(k).optString("text"));
    String s=sb.toString().trim();
    if(!s.isEmpty()&&!out.contains(s))out.add(s);
   }
  }
  return out;
 }

 static ArrayList<Track> searchYtMusic(String q)throws Exception{
  JSONObject client=new JSONObject().put("clientName","WEB_REMIX").put("clientVersion","1.20241201.01.00").put("hl","en").put("gl","IN");
  JSONObject req=new JSONObject().put("context",new JSONObject().put("client",client)).put("query",q);
  JSONObject res=new JSONObject(httpPost("https://music.youtube.com/youtubei/v1/search?prettyPrint=false",req.toString()));
  ArrayList<Track> out=new ArrayList<>();
  HashSet<String> seen=new HashSet<>();
  findMusicItems(res,out,seen);
  return out;
 }

 static ArrayList<Track> fetchPlaylist(String input)throws Exception{
  String id=input.trim();
  int ix=id.indexOf("list=");
  if(ix>=0){id=id.substring(ix+5);int amp=id.indexOf('&');if(amp>0)id=id.substring(0,amp);}
  if(!id.startsWith("VL"))id="VL"+id;
  JSONObject client=new JSONObject().put("clientName","WEB_REMIX").put("clientVersion","1.20241201.01.00").put("hl","en").put("gl","IN");
  JSONObject req=new JSONObject().put("context",new JSONObject().put("client",client)).put("browseId",id);
  JSONObject res=new JSONObject(httpPost("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",req.toString()));
  ArrayList<Track> out=new ArrayList<>();
  HashSet<String> seen=new HashSet<>();
  findMusicItems(res,out,seen);
  return out;
 }

 static ArrayList<Track> fetchRadio(String vid)throws Exception{
  JSONObject client=new JSONObject().put("clientName","WEB_REMIX").put("clientVersion","1.20241201.01.00").put("hl","en").put("gl","IN");
  JSONObject req=new JSONObject().put("context",new JSONObject().put("client",client)).put("videoId",vid).put("playlistId","RDAMVM"+vid);
  JSONObject res=new JSONObject(httpPost("https://music.youtube.com/youtubei/v1/next?prettyPrint=false",req.toString()));
  ArrayList<Track> out=new ArrayList<>();
  HashSet<String> seen=new HashSet<>();
  findPanelItems(res,out,seen);
  return out;
 }

 static void findPanelItems(Object node,ArrayList<Track> out,HashSet<String> seen){
  if(node instanceof JSONObject){
   JSONObject o=(JSONObject)node;
   if(o.has("playlistPanelVideoRenderer")){
    JSONObject p=o.optJSONObject("playlistPanelVideoRenderer");
    if(p!=null){
     String vid=p.optString("videoId");
     if(!vid.isEmpty()&&seen.add(vid)){
      String title=runsAll(p.optJSONObject("title"));
      String artist=runsText(p.optJSONObject("shortBylineText"),0);
      String dur=runsText(p.optJSONObject("lengthText"),0);
      if(!title.isEmpty())out.add(new Track(vid,title,artist,dur,"https://i.ytimg.com/vi/"+vid+"/hqdefault.jpg"));
     }
    }
    return;
   }
   Iterator<String> it=o.keys();
   while(it.hasNext())findPanelItems(o.opt(it.next()),out,seen);
  }else if(node instanceof JSONArray){
   JSONArray a=(JSONArray)node;
   for(int i=0;i<a.length();i++)findPanelItems(a.opt(i),out,seen);
  }
 }

 static void findMusicItems(Object node,ArrayList<Track> out,HashSet<String> seen){
  if(node instanceof JSONObject){
   JSONObject o=(JSONObject)node;
   if(o.has("musicResponsiveListItemRenderer")){
    addItem(o.optJSONObject("musicResponsiveListItemRenderer"),out,seen);
    return;
   }
   Iterator<String> it=o.keys();
   while(it.hasNext())findMusicItems(o.opt(it.next()),out,seen);
  }else if(node instanceof JSONArray){
   JSONArray a=(JSONArray)node;
   for(int i=0;i<a.length();i++)findMusicItems(a.opt(i),out,seen);
  }
 }

 static void addItem(JSONObject it,ArrayList<Track> out,HashSet<String> seen){
  if(it==null)return;
  JSONObject pid=it.optJSONObject("playlistItemData");
  String vid=pid!=null?pid.optString("videoId"):"";
  if(vid.isEmpty()||!seen.add(vid))return;
  JSONArray cols=it.optJSONArray("flexColumns");
  if(cols==null||cols.length()<2)return;
  String title=runsText(cols.optJSONObject(0).optJSONObject("musicResponsiveListItemFlexColumnRenderer").optJSONObject("text"),0);
  JSONObject subObj=cols.optJSONObject(1).optJSONObject("musicResponsiveListItemFlexColumnRenderer").optJSONObject("text");
  String artist=runsText(subObj,0);
  String dur=runsLast(subObj);
  if(!dur.contains(":"))dur="";
  if(!title.isEmpty())out.add(new Track(vid,title,artist,dur,"https://i.ytimg.com/vi/"+vid+"/hqdefault.jpg"));
 }

 static String runsAll(JSONObject o){
  if(o==null)return "";
  JSONArray r=o.optJSONArray("runs");
  if(r==null)return "";
  StringBuilder sb=new StringBuilder();
  for(int i=0;i<r.length();i++)sb.append(r.optJSONObject(i).optString("text"));
  return sb.toString();
 }
 static String runsText(JSONObject o,int idx){
  if(o==null)return "";
  JSONArray r=o.optJSONArray("runs");
  JSONObject it=r!=null?r.optJSONObject(idx):null;
  return it!=null?it.optString("text"):"";
 }
 static String runsLast(JSONObject o){
  if(o==null)return "";
  JSONArray r=o.optJSONArray("runs");
  JSONObject it=r!=null&&r.length()>0?r.optJSONObject(r.length()-1):null;
  return it!=null?it.optString("text"):"";
 }

 SharedPreferences prefs;
 ArrayList<Track> tracks=new ArrayList<>(),favs=new ArrayList<>(),recent=new ArrayList<>();
 ArrayList<String> plNames=new ArrayList<>(),plUrls=new ArrayList<>();
 int tab=2,cursor=2,pos=0,plIndex=0,theme=0,playerBtn=1;
 boolean rail=false,loading=false,ambient=false,playerFocus=false;
 int accent(){return ACCENTS[theme%ACCENTS.length];}
 String query="",playlistUrl="",err="";
 Board board;
 final ExecutorService io=Executors.newFixedThreadPool(2);
 final Handler handler=new Handler(Looper.getMainLooper());
 final LruCache<String,Bitmap> thumbs=new LruCache<>(64);
 final HashSet<String> pending=new HashSet<>();

 protected void onCreate(Bundle b){
  super.onCreate(b);
  prefs=getSharedPreferences("duskmusic",0);
  theme=Math.max(0,Math.min(prefs.getInt("theme",0),ACCENTS.length-1));
  loadPlaylists();
  loadList("favs",favs);
  loadList("recent",recent);
  startService(new Intent(this,PlayerService.class));
  PlayerService.ui=this;
  board=new Board(this);
  setContentView(board);
  loadTab(2);
 }
 protected void onResume(){super.onResume();PlayerService.ui=this;redraw();}
 protected void onDestroy(){if(PlayerService.ui==this)PlayerService.ui=null;io.shutdownNow();handler.removeCallbacksAndMessages(null);super.onDestroy();}
 void redraw(){if(board!=null)board.postInvalidateOnAnimation();}

 void loadPlaylists(){
  plNames.clear();plUrls.clear();
  try{
   JSONArray a=new JSONArray(prefs.getString("playlists","[]"));
   for(int i=0;i<a.length();i++){
    JSONObject o=a.getJSONObject(i);
    plNames.add(o.optString("n","Playlist"));plUrls.add(o.optString("u"));
   }
  }catch(Exception ignored){}
  if(plUrls.isEmpty()){
   String old=prefs.getString("playlist",DEFAULT_PLAYLIST);
   plNames.add("My Playlist");plUrls.add(old.isEmpty()?DEFAULT_PLAYLIST:old);
   savePlaylists();
  }
  plIndex=Math.max(0,Math.min(prefs.getInt("plIndex",0),plUrls.size()-1));
  playlistUrl=plUrls.get(plIndex);
 }
 void savePlaylists(){
  JSONArray a=new JSONArray();
  for(int i=0;i<plUrls.size();i++)try{a.put(new JSONObject().put("n",plNames.get(i)).put("u",plUrls.get(i)));}catch(Exception ignored){}
  prefs.edit().putString("playlists",a.toString()).putInt("plIndex",plIndex).apply();
 }

 void loadList(String k,ArrayList<Track> dst){
  dst.clear();
  try{JSONArray a=new JSONArray(prefs.getString(k,"[]"));for(int i=0;i<a.length();i++)dst.add(Track.fromJson(a.getJSONObject(i)));}catch(Exception ignored){}
 }
 void saveList(String k,ArrayList<Track> src){
  JSONArray a=new JSONArray();
  for(Track t:src)try{a.put(t.toJson());}catch(Exception ignored){}
  prefs.edit().putString(k,a.toString()).apply();
 }
 void rememberRecent(Track t){
  if(t==null)return;
  for(int i=recent.size()-1;i>=0;i--)if(recent.get(i).id.equals(t.id))recent.remove(i);
  recent.add(0,t);if(recent.size()>30)recent.remove(30);
  saveList("recent",recent);
  if(tab==4){tracks.clear();tracks.addAll(recent);redraw();}
 }
 boolean isFav(Track t){for(Track f:favs)if(f.id.equals(t.id))return true;return false;}
 void toggleFav(Track t){
  if(t==null)return;
  boolean removed=false;
  for(int i=favs.size()-1;i>=0;i--)if(favs.get(i).id.equals(t.id)){favs.remove(i);removed=true;}
  if(!removed)favs.add(0,t);
  saveList("favs",favs);
  if(tab==3){tracks.clear();tracks.addAll(favs);pos=Math.min(pos,Math.max(0,tracks.size()-1));}
  Toast.makeText(this,removed?"Removed from Favourites":"Added to Favourites",Toast.LENGTH_SHORT).show();
  redraw();
 }

 void loadTab(int idx){
  tab=idx;cursor=idx;rail=false;playerFocus=false;pos=0;err="";
  if(idx==0){openSearch();return;}
  if(idx==2){loadPlaylist(playlistUrl);return;}
  if(idx==3){tracks.clear();tracks.addAll(favs);loading=false;redraw();return;}
  if(idx==4){tracks.clear();tracks.addAll(recent);loading=false;redraw();return;}
  fetchTracks(QUERIES[idx]);
 }

 void fetchTracks(String q){
  loading=true;err="";tracks.clear();redraw();
  io.execute(()->{
   try{
    ArrayList<Track> res=searchYtMusic(q);
    handler.post(()->{
     if(isDestroyed())return;
     loading=false;tracks.clear();tracks.addAll(res);pos=0;
     if(tracks.isEmpty())err="No songs found";
     redraw();
    });
   }catch(Exception ex){
    handler.post(()->{if(isDestroyed())return;loading=false;err="Check connection & retry";redraw();});
   }
  });
 }

 void loadPlaylist(String url){
  loading=true;err="";tracks.clear();redraw();
  io.execute(()->{
   try{
    ArrayList<Track> res=fetchPlaylist(url);
    handler.post(()->{
     if(isDestroyed())return;
     loading=false;tracks.clear();tracks.addAll(res);pos=0;
     if(tracks.isEmpty())err="Playlist empty or private";
     redraw();
    });
   }catch(Exception ex){
    handler.post(()->{if(isDestroyed())return;loading=false;err="Could not load playlist";redraw();});
   }
  });
 }

 void openSearch(){
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(28,22,28,16);
  android.graphics.drawable.GradientDrawable boxBg=new android.graphics.drawable.GradientDrawable();
  boxBg.setColor(0xff182034);boxBg.setCornerRadius(16);boxBg.setStroke(2,(accent()&0xffffff)|0x88000000);
  EditText input=new EditText(this);
  input.setHint("Speak (Mic) or type song, artist, mood");input.setSingleLine();
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  input.setText(query);input.selectAll();input.setPadding(22,16,22,16);
  input.setTextColor(Color.WHITE);input.setHintTextColor(0xff94a3b8);input.setBackground(boxBg);
  root.addView(input);

  ArrayList<String> sugData=new ArrayList<>();
  ListView sugList=new ListView(this);sugList.setDividerHeight(0);sugList.setPadding(0,10,0,0);
  ArrayAdapter<String> sugAd=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,sugData){
   public View getView(int i,View v,ViewGroup g){
    TextView tv=(TextView)super.getView(i,v,g);
    tv.setTextColor(0xffe2e8f0);tv.setTextSize(16);tv.setSingleLine(true);tv.setEllipsize(TextUtils.TruncateAt.END);
    return tv;
   }
  };
  sugList.setAdapter(sugAd);
  root.addView(sugList,new LinearLayout.LayoutParams(-1,240));

  AlertDialog d=new AlertDialog.Builder(this).setTitle("Search YouTube Music").setView(root)
   .setPositiveButton("Search",(x,i)->{
    String q=input.getText().toString().trim();
    if(q.isEmpty())return;
    query=q;tab=0;cursor=0;rail=false;playerFocus=false;fetchTracks(q);
   })
   .setNegativeButton("Cancel",(x,i)->{if(tracks.isEmpty())loadTab(2);}).create();

  sugList.setOnItemClickListener((v,b,i,l)->{
   String q=sugData.get(i);d.dismiss();
   query=q;tab=0;cursor=0;rail=false;playerFocus=false;fetchTracks(q);
  });
  final Runnable[] pendingSug=new Runnable[1];
  input.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int st,int c,int a){}
   public void onTextChanged(CharSequence s,int st,int b,int c){}
   public void afterTextChanged(Editable s){
    if(pendingSug[0]!=null)handler.removeCallbacks(pendingSug[0]);
    String q=s.toString().trim();
    if(q.length()<2){sugData.clear();sugAd.notifyDataSetChanged();return;}
    pendingSug[0]=()->io.execute(()->{
     try{
      ArrayList<String> list=fetchSuggestions(q);
      handler.post(()->{if(!d.isShowing())return;sugData.clear();sugData.addAll(list);sugAd.notifyDataSetChanged();});
     }catch(Exception ignored){}
    });
    handler.postDelayed(pendingSug[0],240);
   }
  });
  input.setOnEditorActionListener((v,a,e)->{d.getButton(-1).performClick();return true;});
  d.show();
  if(d.getWindow()!=null){
   d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
   d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff111726));
   d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
  }
  input.requestFocus();
  input.postDelayed(()->{
   android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
   if(imm!=null)imm.showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
  },120);
 }

 void openMenu(){
  PlayerService ps=PlayerService.instance;
  boolean sh=ps!=null&&ps.shuffleOn;
  int rep=ps!=null?ps.repeatMode:0;
  boolean rad=ps==null||ps.autoRadio;
  String[] repNames={"Off","All","One"};
  ArrayList<String> opts=new ArrayList<>(Arrays.asList(
   "Ambient Vinyl View   ·   "+(ambient?"On":"Off"),
   "Up Next Queue",
   "Shuffle   ·   "+(sh?"On":"Off"),
   "Repeat   ·   "+repNames[rep],
   "Auto-Radio   ·   "+(rad?"On":"Off"),
   "Dusk Theme   ·   "+THEMES[theme],
   "Switch / Add Playlist",
   "Shuffle current list now"
  ));
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Dusk Music Options")
   .setItems(opts.toArray(new String[0]),(x,i)->{
    if(i==0){ambient=!ambient;rail=false;playerFocus=false;redraw();return;}
    if(i==5){theme=(theme+1)%ACCENTS.length;prefs.edit().putInt("theme",theme).apply();redraw();return;}
    if(ps==null)return;
    if(i==1){openQueueSheet();return;}
    if(i==2){ps.shuffleOn=!ps.shuffleOn;if(ps.shuffleOn)ps.shuffleRemaining();redraw();}
    if(i==3){ps.repeatMode=(ps.repeatMode+1)%3;redraw();}
    if(i==4){ps.autoRadio=!ps.autoRadio;redraw();}
    if(i==6)openPlaylistsSheet();
    if(i==7&&!tracks.isEmpty()){
     ArrayList<Track> copy=new ArrayList<>(tracks);
     Collections.shuffle(copy);
     ps.playQueue(copy,0,tab!=2);
    }
   }).create();
  d.show();
  if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff141926));
 }

 void openQueueSheet(){
  PlayerService ps=PlayerService.instance;
  if(ps==null||ps.queue.isEmpty()){Toast.makeText(this,"Queue is empty",Toast.LENGTH_SHORT).show();return;}
  ArrayList<String> items=new ArrayList<>();
  for(int i=0;i<ps.queue.size();i++){
   Track t=ps.queue.get(i);
   items.add((i==ps.index?"▶  ":"")+(i+1)+". "+t.title+(t.artist.isEmpty()?"":" — "+t.artist));
  }
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Up Next Queue")
   .setItems(items.toArray(new String[0]),(x,i)->ps.playQueue(ps.queue,i,tab!=2)).create();
  d.show();
  if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff141926));
 }

 void openPlaylistsSheet(){
  ArrayList<String> opts=new ArrayList<>();
  for(int i=0;i<plNames.size();i++)opts.add(plNames.get(i)+(i==plIndex?"   ✓":""));
  opts.add("+ Add YouTube Music playlist URL");
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Playlists")
   .setItems(opts.toArray(new String[0]),(x,i)->{
    if(i==plNames.size()){openPlaylistDialog();return;}
    plIndex=i;playlistUrl=plUrls.get(i);savePlaylists();
    tab=2;cursor=2;rail=false;loadPlaylist(playlistUrl);
   }).create();
  d.show();
  if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff141926));
 }

 void openPlaylistDialog(){
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(28,20,28,12);
  EditText nameIn=new EditText(this);nameIn.setHint("Playlist name (e.g. Chill Mix)");nameIn.setSingleLine();
  EditText urlIn=new EditText(this);urlIn.setHint("Paste YT Music playlist URL or ID (PL...)");urlIn.setSingleLine();
  box.addView(nameIn);box.addView(urlIn);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Add YT Music Playlist").setView(box)
   .setPositiveButton("Load",(x,i)->{
    String u=urlIn.getText().toString().trim();
    if(u.isEmpty())return;
    String n=nameIn.getText().toString().trim();
    if(n.isEmpty())n="Playlist "+(plNames.size()+1);
    plNames.add(n);plUrls.add(u);plIndex=plUrls.size()-1;playlistUrl=u;savePlaylists();
    tab=2;cursor=2;rail=false;loadPlaylist(u);
   })
   .setNegativeButton("Cancel",null).create();
  d.show();urlIn.requestFocus();
 }

 Bitmap thumbFor(Track t){
  Bitmap b=thumbs.get(t.id);
  if(b==null&&pending.add(t.id)){
   io.execute(()->{
    Bitmap bmp=fetchBitmap(t.thumb);
    handler.post(()->{if(!isDestroyed()&&bmp!=null)thumbs.put(t.id,bmp);pending.remove(t.id);redraw();});
   });
  }
  return b;
 }

 boolean held,down;
 Runnable holdTask=()->{if(down&&!rail&&!playerFocus&&pos>=0&&pos<tracks.size()){held=true;toggleFav(tracks.get(pos));}};
 public boolean onKeyDown(int k,KeyEvent e){
  if(k==23||k==66){if(e.getRepeatCount()==0){held=false;down=true;handler.postDelayed(holdTask,450);}return true;}
  if(k==84){openSearch();return true;}
  if(k==82){openMenu();return true;}
  if(k==85||k==126||k==127){if(PlayerService.instance!=null)PlayerService.instance.toggle();return true;}
  if(k==87){if(PlayerService.instance!=null)PlayerService.instance.next(1);return true;}
  if(k==88){if(PlayerService.instance!=null)PlayerService.instance.next(-1);return true;}
  if(k==19||k==20){
   int d=k==19?-1:1;
   if(playerFocus){playerBtn=Math.floorMod(playerBtn+d,5);}
   else if(rail)cursor=Math.floorMod(cursor+d,TABS.length);
   else if(!tracks.isEmpty())pos=Math.floorMod(pos+d,tracks.size());
   redraw();return true;
  }
  if(k==21){
   if(e.getRepeatCount()>0)return true;
   if(playerFocus){if(playerBtn>0)playerBtn--;else playerFocus=false;redraw();}
   else if(!rail){rail=true;cursor=tab;redraw();}
   return true;
  }
  if(k==22){
   if(e.getRepeatCount()>0)return true;
   if(rail)loadTab(cursor);
   else if(playerFocus){playerBtn=Math.min(4,playerBtn+1);redraw();}
   else{playerFocus=true;playerBtn=1;redraw();}
   return true;
  }
  return super.onKeyDown(k,e);
 }
 public boolean onKeyUp(int k,KeyEvent e){
  if(k==23||k==66){
   handler.removeCallbacks(holdTask);boolean click=down&&!held&&!e.isCanceled();down=false;
   if(click){
    if(rail)loadTab(cursor);
    else if(playerFocus){
     PlayerService ps=PlayerService.instance;
     if(playerBtn==0&&ps!=null)ps.next(-1);
     else if(playerBtn==1&&ps!=null)ps.toggle();
     else if(playerBtn==2&&ps!=null)ps.next(1);
     else if(playerBtn==3&&ps!=null){ps.shuffleOn=!ps.shuffleOn;if(ps.shuffleOn)ps.shuffleRemaining();redraw();}
     else if(playerBtn==4){ambient=!ambient;playerFocus=false;redraw();}
    }else if(!tracks.isEmpty()&&PlayerService.instance!=null)PlayerService.instance.playQueue(tracks,pos,tab!=2);
   }
   return true;
  }
  return super.onKeyUp(k,e);
 }
 public void onBackPressed(){
  if(ambient){ambient=false;redraw();return;}
  if(playerFocus){playerFocus=false;redraw();return;}
  if(rail){rail=false;cursor=tab;redraw();return;}
  finish();
 }

 class Board extends View {
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  Typeface med=Typeface.create("sans-serif-medium",0),reg=Typeface.create("sans-serif",0);
  float spin=0;
  Board(Context c){super(c);}
  void box(Canvas cv,float x,float y,float w,float h,float r,int col){p.setColor(col);cv.drawRoundRect(x,y,x+w,y+h,r,r,p);}
  void txt(Canvas cv,String s,float x,float y,float sz,int col,boolean bold,float max){
   p.setColor(col);p.setTypeface(bold?med:reg);p.setTextSize(sz);
   if(p.measureText(s)>max){int n=p.breakText(s,true,Math.max(0,max-p.measureText("…")),null);s=s.substring(0,n)+"…";}
   cv.drawText(s,x,y,p);
  }
  protected void onDraw(Canvas cv){
   cv.scale(getWidth()/1280f,getHeight()/720f);
   int ac=accent();boolean silver=theme==0;
   p.setShader(new LinearGradient(0,0,0,720,silver?0xff181c24:0xff0e1322,silver?0xff0c0e14:0xff060810,Shader.TileMode.CLAMP));
   cv.drawRect(0,0,1280,720,p);p.setShader(null);
   p.setShader(new RadialGradient(1030,170,680,silver?0x18ffffff:((ac&0xffffff)|0x24000000),0,Shader.TileMode.CLAMP));
   cv.drawRect(0,0,1280,720,p);p.setShader(null);

   box(cv,0,0,256,720,0,0x55060912);
   box(cv,256,36,1,608,0,0x1effffff);
   p.setColor(ac);cv.drawCircle(52,60,15,p);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(INK);cv.drawCircle(52,60,9.5f,p);
   p.setStyle(Paint.Style.FILL);Path tri=new Path();tri.moveTo(49,55);tri.lineTo(57,60);tri.lineTo(49,65);tri.close();cv.drawPath(tri,p);
   txt(cv,"Dusk Music",78,68,24,CREAM,true,165);

   for(int i=0;i<TABS.length;i++){
    int y=126+i*56;
    boolean pick=rail&&i==cursor,on=i==tab;
    if(pick||on){
     box(cv,22,y-22,212,44,14,pick?((ac&0xffffff)|0x36000000):0x16ffffff);
     if(pick){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);box(cv,22,y-22,212,44,14,ac);p.setStyle(Paint.Style.FILL);}
    }
    int ic=pick||on?ac:SOFT;
    drawTabIcon(cv,i,44,y,ic);
    txt(cv,TABS[i],70,y+6.5f,17.5f,pick?CREAM:on?ac:SOFT,pick||on,152);
   }

   String head=tab==0&&!query.isEmpty()?"“"+query+"”":tab==2&&plIndex<plNames.size()?plNames.get(plIndex):TABS[tab];
   txt(cv,head,292,70,30,CREAM,true,420);
   txt(cv,"YOUTUBE MUSIC  ·  "+THEMES[theme].toUpperCase(Locale.ROOT),650,66,12.5f,(ac&0xffffff)|0xcc000000,true,210);
   if(loading)txt(cv,"Loading songs…",292,150,19,SOFT,false,450);
   else if(!err.isEmpty())txt(cv,err,292,150,19,WARM,false,450);
   else if(tracks.isEmpty())txt(cv,tab==4?"Played songs appear here":tab==3?"Hold OK on any song to ★ Favourite":tab==2?"Press Menu to import playlist":"No songs here",292,150,19,SOFT,false,480);

   PlayerService ps=PlayerService.instance;
   Track now=ps!=null?ps.current:null;
   boolean playing=ps!=null&&ps.state==PlaybackState.STATE_PLAYING;
   if(ambient){
    drawAmbient(cv,ps,now,playing);
    return;
   }

   int count=7,offset=Math.max(0,Math.min(pos-count/2,tracks.size()-count));
   for(int i=offset;i<Math.min(tracks.size(),offset+count);i++){
    Track t=tracks.get(i);
    boolean on=i==pos,focus=on&&!rail&&!playerFocus,isNow=now!=null&&now.id.equals(t.id);
    int y=104+(i-offset)*74;
    box(cv,288,y,500,64,16,focus?0x26ffffff:on?0x18ffffff:0x0bffffff);
    if(focus){
     p.setShader(new RadialGradient(340,y+32,280,(ac&0xffffff)|0x2e000000,0,Shader.TileMode.CLAMP));
     box(cv,288,y,500,64,16,CREAM);p.setShader(null);
     p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.2f);box(cv,288,y,500,64,16,ac);p.setStyle(Paint.Style.FILL);
    }else if(on){
     p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f);box(cv,288,y,500,64,16,0x36ffffff);p.setStyle(Paint.Style.FILL);
    }
    Bitmap tb=thumbFor(t);
    box(cv,300,y+8,48,48,10,0xff1a2030);
    if(tb!=null){
     cv.save();Path cl=new Path();cl.addRoundRect(300,y+8,348,y+56,10,10,Path.Direction.CW);cv.clipPath(cl);
     cv.drawBitmap(tb,null,new RectF(300,y+8,348,y+56),p);cv.restore();
    }
    if(isNow&&playing){
     box(cv,300,y+8,48,48,10,0x88080c16);
     double tt=System.currentTimeMillis()*0.011;
     for(int b=0;b<3;b++){
      float bh=7f+11f*(float)(0.5+0.5*Math.sin(tt+b*1.6));
      box(cv,312+b*9,y+44-bh,5,bh,2,ac);
     }
    }
    txt(cv,t.title,362,y+29,17,isNow?ac:CREAM,true,330);
    txt(cv,t.artist,362,y+49,13.5f,focus?SOFT:DIM,false,290);
    if(isFav(t))txt(cv,"★",714,y+38,16,ac,true,24);
    txt(cv,t.duration,740,y+38,13.5f,focus?SOFT:DIM,false,46);
   }

   // Right Frosted Midnight Glass Turntable Card
   box(cv,816,104,424,514,26,silver?0x771b202c:0x66121828);
   p.setShader(new RadialGradient(1028,234,190,silver?0x16ffffff:((ac&0xffffff)|0x24000000),0,Shader.TileMode.CLAMP));
   box(cv,816,104,424,514,26,CREAM);p.setShader(null);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(playerFocus?2.2f:1.4f);box(cv,816,104,424,514,26,playerFocus?ac:0x2effffff);p.setStyle(Paint.Style.FILL);
   float dx=1028,dy=234,dr=98;
   if(playing){spin=(spin+1.2f)%360f;postInvalidateOnAnimation();}
   cv.save();cv.translate(dx,dy);cv.rotate(spin);
   p.setColor(0xff090c14);cv.drawCircle(0,0,dr,p);
   Bitmap art=ps!=null&&ps.currentArt!=null?ps.currentArt:(now!=null?thumbs.get(now.id):null);
   if(art!=null){
    cv.save();Path cl=new Path();cl.addCircle(0,0,dr-7,Path.Direction.CW);cv.clipPath(cl);
    cv.drawBitmap(art,null,new RectF(-(dr-7),-(dr-7),dr-7,dr-7),p);cv.restore();
   }else{
    p.setShader(new LinearGradient(-dr,-dr,dr,dr,0xff273047,0xff141928,Shader.TileMode.CLAMP));
    cv.drawCircle(0,0,dr-7,p);p.setShader(null);
    p.setColor(ac);cv.drawCircle(-8,16,12,p);cv.drawRect(0,-28,8,16,p);cv.drawRect(0,-28,24,-20,p);
   }
   p.setStyle(Paint.Style.STROKE);p.setColor(0x33ffffff);p.setStrokeWidth(1.3f);
   cv.drawCircle(0,0,dr-2,p);cv.drawCircle(0,0,dr-6,p);cv.drawCircle(0,0,dr-26,p);
   p.setStyle(Paint.Style.FILL);p.setColor(0xff10141d);cv.drawCircle(0,0,16,p);
   p.setStyle(Paint.Style.STROKE);p.setColor(0x99ffffff);p.setStrokeWidth(1.5f);cv.drawCircle(0,0,16,p);
   p.setStyle(Paint.Style.FILL);p.setColor(CREAM);cv.drawCircle(0,0,4.2f,p);
   cv.restore();

   // Turntable Tonearm
   float px=dx+dr+18,py=134;
   p.setColor(0xff232b3d);cv.drawCircle(px,py,9.5f,p);
   p.setStyle(Paint.Style.STROKE);p.setColor(0x88ffffff);p.setStrokeWidth(1.5f);cv.drawCircle(px,py,9.5f,p);
   cv.save();cv.translate(px,py);cv.rotate(playing?25f:8f);
   p.setColor(0xffe2e8f0);p.setStrokeWidth(3.2f);cv.drawLine(0,0,-9,82,p);cv.drawLine(-9,82,-24,108,p);
   p.setStyle(Paint.Style.FILL);box(cv,-28,104,10,15,2.5f,ac);
   cv.restore();

   String nt=now!=null?now.title:"Pick a song";
   String na=now!=null?now.artist:"Dusk Music · Background ready";
   p.setTextAlign(Paint.Align.CENTER);
   txt(cv,nt,1028,370,21,CREAM,true,368);
   txt(cv,na,1028,397,14.5f,SOFT,false,368);
   if(ps!=null&&!ps.statusMsg.isEmpty()){
    txt(cv,ps.statusMsg,1028,422,13.5f,WARM,true,320);
   }else if(ps!=null&&ps.queue.size()>1){
    int ni=(ps.index+1)%ps.queue.size();
    if(ni!=ps.index)txt(cv,"UP NEXT · "+ps.queue.get(ni).title,1028,422,12.5f,WARM,false,360);
   }

   if(ps!=null&&ps.mp!=null&&playing){
    int cur=(int)(ps.mp.getCurrentPosition()/1000),tot=Math.max(1,(int)(ps.mp.getDuration()/1000));
    float pct=Math.min(1f,cur/(float)tot);
    box(cv,873,444,310,4.5f,2.2f,0x28ffffff);
    box(cv,873,444,Math.max(8,310*pct),4.5f,2.2f,ac);
    p.setTextAlign(Paint.Align.LEFT);txt(cv,fmt(cur),873,468,12.5f,SOFT,false,60);
    p.setTextAlign(Paint.Align.RIGHT);txt(cv,fmt(tot),1183,468,12.5f,SOFT,false,60);
   }
   for(int b=0;b<5;b++)drawPlayerBtn(cv,904+b*62,516,b,playerFocus&&playerBtn==b,playing,ps!=null&&ps.shuffleOn,ac);
   p.setTextAlign(Paint.Align.CENTER);
   String mode=(ps!=null&&ps.shuffleOn?"SHUFFLE  •  ":"")+(ps!=null&&ps.repeatMode>0?(ps.repeatMode==2?"REPEAT ONE  •  ":"REPEAT ALL  •  "):"")+(ps==null||ps.autoRadio?"RADIO ON":"RADIO OFF")+"  •  "+THEMES[theme].toUpperCase(Locale.ROOT);
   txt(cv,mode,1028,582,12,DIM,true,372);
   p.setTextAlign(Paint.Align.LEFT);

   box(cv,292,650,948,1,0,0x20ffffff);
   txt(cv,"←  Tabs   •   ↑ ↓  Songs   •   →  Player   •   OK  Play   •   Hold OK  ★   •   Menu  Theme / Queue / Playlists",292,684,14.5f,SOFT,false,948);
  }
  void drawTabIcon(Canvas cv,int idx,float cx,float cy,int col){
   p.setColor(col);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);
   if(idx==0){cv.drawCircle(cx-2,cy-2,6,p);cv.drawLine(cx+2.5f,cy+2.5f,cx+7.5f,cy+7.5f,p);}
   else if(idx==1){Path pt=new Path();pt.moveTo(cx-7,cy+5);pt.lineTo(cx-2,cy-1);pt.lineTo(cx+2,cy+2);pt.lineTo(cx+7,cy-5);cv.drawPath(pt,p);}
   else if(idx==2){for(int j=-1;j<=1;j++)cv.drawLine(cx-7,cy+j*5,cx+7,cy+j*5,p);}
   else if(idx==3){p.setStyle(Paint.Style.FILL);p.setTextSize(16);p.setTextAlign(Paint.Align.CENTER);cv.drawText("★",cx,cy+5.5f,p);p.setTextAlign(Paint.Align.LEFT);}
   else{cv.drawCircle(cx,cy,7,p);cv.drawLine(cx,cy-4,cx,cy,p);cv.drawLine(cx,cy,cx+3.5f,cy+2,p);}
   p.setStyle(Paint.Style.FILL);
  }
  void drawPlayerBtn(Canvas cv,float bx,float by,int b,boolean bf,boolean playing,boolean shuf,int ac){
   box(cv,bx-20,by-20,40,40,20,bf?((ac&0xffffff)|0x40000000):0x18ffffff);
   if(bf){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.2f);box(cv,bx-20,by-20,40,40,20,ac);p.setStyle(Paint.Style.FILL);}
   int fg=bf?ac:(b==3&&shuf)?ac:CREAM;
   p.setColor(fg);
   if(b==0){
    box(cv,bx-8,by-6,2.5f,12,1,fg);
    Path pt=new Path();pt.moveTo(bx-4,by);pt.lineTo(bx+7,by-6);pt.lineTo(bx+7,by+6);pt.close();cv.drawPath(pt,p);
   }else if(b==1){
    if(playing){box(cv,bx-5.5f,by-6.5f,3.5f,13,1,fg);box(cv,bx+2,by-6.5f,3.5f,13,1,fg);}
    else{Path pt=new Path();pt.moveTo(bx-4,by-7);pt.lineTo(bx+7,by);pt.lineTo(bx-4,by+7);pt.close();cv.drawPath(pt,p);}
   }else if(b==2){
    Path pt=new Path();pt.moveTo(bx-7,by-6);pt.lineTo(bx+4,by);pt.lineTo(bx-7,by+6);pt.close();cv.drawPath(pt,p);
    box(cv,bx+5.5f,by-6,2.5f,12,1,fg);
   }else if(b==3){
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);
    cv.drawLine(bx-7,by-4,bx+7,by+4,p);cv.drawLine(bx-7,by+4,bx+7,by-4,p);
    p.setStyle(Paint.Style.FILL);
   }else{
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);
    cv.drawCircle(bx,by,7,p);cv.drawCircle(bx,by,2.2f,p);
    p.setStyle(Paint.Style.FILL);
   }
  }
  String fmt(int s){return (s/60)+":"+(s%60<10?"0":"")+(s%60);}
  void drawAmbient(Canvas cv,PlayerService ps,Track now,boolean playing){
   int ac=accent();boolean silver=theme==0;
   p.setShader(new LinearGradient(0,0,0,720,silver?0xff181c24:0xff0e1322,silver?0xff090b10:0xff060810,Shader.TileMode.CLAMP));
   cv.drawRect(0,0,1280,720,p);p.setShader(null);
   p.setShader(new RadialGradient(640,260,520,silver?0x22ffffff:((ac&0xffffff)|0x26000000),0,Shader.TileMode.CLAMP));
   cv.drawRect(0,0,1280,720,p);p.setShader(null);
   float dx=640,dy=262,dr=146;
   if(playing){spin=(spin+1.1f)%360f;postInvalidateOnAnimation();}
   cv.save();cv.translate(dx,dy);cv.rotate(spin);
   p.setColor(0xff0b0d13);cv.drawCircle(0,0,dr,p);
   Bitmap art=ps!=null&&ps.currentArt!=null?ps.currentArt:(now!=null?thumbs.get(now.id):null);
   if(art!=null){
    cv.save();Path cl=new Path();cl.addCircle(0,0,dr-9,Path.Direction.CW);cv.clipPath(cl);
    cv.drawBitmap(art,null,new RectF(-(dr-9),-(dr-9),dr-9,dr-9),p);cv.restore();
   }else{
    p.setShader(new LinearGradient(-dr,-dr,dr,dr,0xff273047,0xff141928,Shader.TileMode.CLAMP));
    cv.drawCircle(0,0,dr-9,p);p.setShader(null);
    p.setColor(ac);cv.drawCircle(-10,20,16,p);cv.drawRect(0,-36,10,20,p);cv.drawRect(0,-36,30,-26,p);
   }
   p.setStyle(Paint.Style.STROKE);p.setColor(0x33ffffff);p.setStrokeWidth(1.5f);
   cv.drawCircle(0,0,dr-3,p);cv.drawCircle(0,0,dr-8,p);cv.drawCircle(0,0,dr-38,p);
   p.setStyle(Paint.Style.FILL);p.setColor(0xff10141d);cv.drawCircle(0,0,22,p);
   p.setStyle(Paint.Style.STROKE);p.setColor(0x99ffffff);p.setStrokeWidth(1.8f);cv.drawCircle(0,0,22,p);
   p.setStyle(Paint.Style.FILL);p.setColor(CREAM);cv.drawCircle(0,0,6,p);
   cv.restore();
   float px=dx+dr+28,py=112;
   p.setColor(0xff232b3d);cv.drawCircle(px,py,12,p);
   p.setStyle(Paint.Style.STROKE);p.setColor(0x88ffffff);p.setStrokeWidth(1.8f);cv.drawCircle(px,py,12,p);
   cv.save();cv.translate(px,py);cv.rotate(playing?25f:8f);
   p.setColor(0xffe2e8f0);p.setStrokeWidth(4);cv.drawLine(0,0,-14,124,p);cv.drawLine(-14,124,-34,162,p);
   p.setStyle(Paint.Style.FILL);box(cv,-40,157,13,19,3,ac);
   cv.restore();
   p.setTextAlign(Paint.Align.CENTER);
   txt(cv,now!=null?now.title:"Dusk Music",640,468,30,CREAM,true,780);
   txt(cv,now!=null?now.artist:"YouTube Music",640,506,18,SOFT,false,680);
   if(ps!=null&&ps.mp!=null&&playing){
    int cur=(int)(ps.mp.getCurrentPosition()/1000),tot=Math.max(1,(int)(ps.mp.getDuration()/1000));
    float pct=Math.min(1f,cur/(float)tot);
    box(cv,420,544,440,5,2.5f,0x28ffffff);
    box(cv,420,544,Math.max(8,440*pct),5,2.5f,ac);
    p.setTextAlign(Paint.Align.LEFT);txt(cv,fmt(cur),420,572,14,SOFT,false,60);
    p.setTextAlign(Paint.Align.RIGHT);txt(cv,fmt(tot),860,572,14,SOFT,false,60);
    p.setTextAlign(Paint.Align.CENTER);
   }
   if(ps!=null&&ps.queue.size()>1){
    int ni=(ps.index+1)%ps.queue.size();
    if(ni!=ps.index)txt(cv,"Up Next  ·  "+ps.queue.get(ni).title,640,620,15,WARM,false,680);
   }
   txt(cv,"Back  Exit Ambient     •     OK / Right  Play / Pause     •     Menu  Options",640,678,14,DIM,false,800);
   p.setTextAlign(Paint.Align.LEFT);
  }
 }
}

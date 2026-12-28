package in.div.home;
import android.app.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import java.util.*;
import android.text.format.DateFormat;

public class Home extends Activity {
 static final String Y="com.amazon.firetv.youtube", C="in.div.tv", L="com.onemainstream.sonyliv.android", M="in.div.music";
 SharedPreferences pref;
 ArrayList<String> pins=new ArrayList<>();
 int pos;
 Board board;
 View scene;
 final HashMap<String,String> names=new HashMap<>();
 final android.util.LruCache<String,android.graphics.drawable.Drawable> icons=new android.util.LruCache<>(10);
 void refresh(){
  names.clear();icons.evictAll();
  for(int i=pins.size()-1;i>=0;i--){
   try{if(!pm.getApplicationInfo(pins.get(i),0).enabled)pins.remove(i);}
   catch(PackageManager.NameNotFoundException e){pins.remove(i);}
  }
  if(pins.isEmpty())pins.add("com.amazon.venezia");
  pos=Math.max(0,Math.min(pos,pins.size()));
  if(!android.text.TextUtils.join(",",pins).equals(pref.getString("pins","")))save();
 }
 public static class Media extends android.service.notification.NotificationListenerService {
  static volatile Media instance;
  public void onListenerConnected(){instance=this;if(activeHome!=null)activeHome.runOnUiThread(activeHome::mediaSync);}
  public void onListenerDisconnected(){if(instance==this)instance=null;}
 }
 static Home activeHome;
 android.media.AudioManager audio;
 android.media.session.MediaSessionManager msm;
 android.media.session.MediaController activeCtrl;
 String mediaTitle="",mediaSub="",mediaNext="",lastArtUri="";
 Bitmap mediaArt,cachedArt;
 boolean mediaPlaying,mediaFocus;
 long mediaPos,mediaDur;
 float discAngle;
 int mediaBtn=1;
 long sleepEnd=0;
 final Runnable sleepTask=()->{
  sleepEnd=0;
  if(activeCtrl!=null){try{activeCtrl.getTransportControls().pause();}catch(Exception ignored){}}
  if(audio==null)audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
  if(audio!=null){
   long now=android.os.SystemClock.uptimeMillis();
   audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_MEDIA_PAUSE,0));
   audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_MEDIA_PAUSE,0));
  }
  if(board!=null){board.postDelayed(this::mediaSync,220);board.invalidate();}
 };
 String sleepLabel(){
  if(sleepEnd<=0)return "Off";
  long rem=sleepEnd-System.currentTimeMillis();
  if(rem<=0){sleepEnd=0;return "Off";}
  return Math.max(1,(int)Math.ceil(rem/60000.0))+"m";
 }
 void setSleep(int mins){
  if(board!=null)board.removeCallbacks(sleepTask);
  if(mins<=0){sleepEnd=0;}
  else{sleepEnd=System.currentTimeMillis()+mins*60000L;if(board!=null)board.postDelayed(sleepTask,mins*60000L);}
  if(board!=null)board.invalidate();
 }
 boolean online(){
  try{
   android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
   android.net.NetworkInfo ni=cm!=null?cm.getActiveNetworkInfo():null;
   return ni!=null&&ni.isConnected();
  }catch(Exception e){return true;}
 }
 final android.media.session.MediaController.Callback mediaCb=new android.media.session.MediaController.Callback(){
  public void onPlaybackStateChanged(android.media.session.PlaybackState s){mediaUpdate();}
  public void onMetadataChanged(android.media.MediaMetadata m){mediaUpdate();}
 };
 void mediaSync(){
  if(audio==null)audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
  if(msm==null)msm=(android.media.session.MediaSessionManager)getSystemService(MEDIA_SESSION_SERVICE);
  if(activeCtrl!=null){try{activeCtrl.unregisterCallback(mediaCb);}catch(Exception ignored){}activeCtrl=null;}
  try{
   List<android.media.session.MediaController> list=msm.getActiveSessions(new ComponentName(this,Media.class));
   if(list!=null&&!list.isEmpty()){
    android.media.session.MediaController paused=null,titled=null;
    for(android.media.session.MediaController mc:list){
     android.media.session.PlaybackState st=mc.getPlaybackState();
     android.media.MediaMetadata md=mc.getMetadata();
     int sc=st!=null?st.getState():0;
     boolean hasMeta=md!=null&&(md.getText(android.media.MediaMetadata.METADATA_KEY_TITLE)!=null||md.getDescription().getTitle()!=null);
     if(sc==android.media.session.PlaybackState.STATE_PLAYING){activeCtrl=mc;break;}
     if(paused==null&&sc==android.media.session.PlaybackState.STATE_PAUSED&&hasMeta)paused=mc;
     if(titled==null&&hasMeta)titled=mc;
    }
    if(activeCtrl==null)activeCtrl=paused!=null?paused:(titled!=null?titled:list.get(0));
    activeCtrl.registerCallback(mediaCb);
   }
  }catch(Exception ignored){}
  mediaUpdate();
 }
 void mediaUpdate(){
  String t="",s="",nx="",artUri="";Bitmap art=null;boolean play=audio!=null&&audio.isMusicActive();long mp=0,md=0;
  if(activeCtrl!=null){
   String pkg=activeCtrl.getPackageName();
   android.media.MediaMetadata m=activeCtrl.getMetadata();
   if(m!=null){
    android.media.MediaDescription desc=m.getDescription();
    CharSequence ct=m.getText(android.media.MediaMetadata.METADATA_KEY_TITLE);
    if(ct==null&&desc!=null)ct=desc.getTitle();
    CharSequence ca=m.getText(android.media.MediaMetadata.METADATA_KEY_ARTIST);
    if(ca==null&&desc!=null)ca=desc.getSubtitle();
    CharSequence cal=m.getText(android.media.MediaMetadata.METADATA_KEY_ALBUM);
    if(ct!=null)t=ct.toString();
    if(ca!=null)s=ca.toString();
    if(cal!=null&&"in.div.music".equals(pkg))nx=cal.toString();
    md=m.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION);
    art=m.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART);
    if(art==null)art=m.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART);
    if(art==null)art=m.getBitmap(android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON);
    if(art==null&&desc!=null)art=desc.getIconBitmap();
    if(art==null){
     String su=m.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
     if(su==null||su.isEmpty())su=m.getString(android.media.MediaMetadata.METADATA_KEY_ART_URI);
     if(su==null||su.isEmpty())su=m.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);
     if((su==null||su.isEmpty())&&desc!=null&&desc.getIconUri()!=null)su=desc.getIconUri().toString();
     if(su!=null)artUri=su;
    }
   }
   android.media.session.PlaybackState st=activeCtrl.getPlaybackState();
   if(st!=null){play=st.getState()==android.media.session.PlaybackState.STATE_PLAYING;mp=st.getPosition();}
   if(t.isEmpty())t=name(pkg);
  }
  if(art==null&&!artUri.isEmpty()){
   if(artUri.equals(lastArtUri)){art=cachedArt;}
   else{
    final String u=artUri;lastArtUri=u;cachedArt=null;
    new Thread(()->{
     Bitmap bmp=null;
     try{
      if(u.startsWith("http://")||u.startsWith("https://")){
       java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(u).openConnection();
       c.setInstanceFollowRedirects(true);
       c.setRequestProperty("User-Agent","Mozilla/5.0");
       c.setConnectTimeout(6000);c.setReadTimeout(8000);
       try(java.io.InputStream in=c.getInputStream()){
        BitmapFactory.Options o=new BitmapFactory.Options();o.inPreferredConfig=Bitmap.Config.RGB_565;
        bmp=BitmapFactory.decodeStream(in,null,o);
       }finally{c.disconnect();}
      }else{
       try(java.io.InputStream in=getContentResolver().openInputStream(android.net.Uri.parse(u))){
        if(in!=null)bmp=BitmapFactory.decodeStream(in);
       }
      }
     }catch(Exception ignored){}
     final Bitmap out=bmp;
     runOnUiThread(()->{
      if(!u.equals(lastArtUri))return;
      if(out!=null){cachedArt=out;mediaArt=out;if(board!=null)board.invalidate();}
      else{lastArtUri="";}
     });
    }).start();
   }
  }else if(art!=null){lastArtUri="";cachedArt=null;}
  if(nx.equals(t))nx="";
  mediaTitle=t;mediaSub=s;mediaNext=nx;mediaArt=art;mediaPlaying=play;mediaPos=mp;mediaDur=md;
  if(board!=null)board.invalidate();
 }
 void mediaSend(int idx){
  int code=idx==0?KeyEvent.KEYCODE_MEDIA_PREVIOUS:idx==1?KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:KeyEvent.KEYCODE_MEDIA_NEXT;
  if(activeCtrl==null)mediaSync();
  if(activeCtrl!=null){
   android.media.session.PlaybackState st=activeCtrl.getPlaybackState();
   long acts=st!=null?st.getActions():0;
   long need=idx==0?android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS:idx==2?android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT:0;
   if(need==0||acts==0||(acts&need)!=0){
    android.media.session.MediaController.TransportControls tc=activeCtrl.getTransportControls();
    if(idx==0)tc.skipToPrevious();
    else if(idx==2)tc.skipToNext();
    else if(mediaPlaying)tc.pause();else tc.play();
    board.postDelayed(this::mediaSync,idx==1?220:520);return;
   }
  }
  if(audio==null)audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
  if(audio!=null){
   long now=android.os.SystemClock.uptimeMillis();
   audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,0));
   audio.dispatchMediaKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_UP,code,0));
   board.postDelayed(this::mediaSync,idx==1?220:520);
  }
 }
 protected void onPause(){active=false;activeHome=null;if(activeCtrl!=null){try{activeCtrl.unregisterCallback(mediaCb);}catch(Exception ignored){}}board.removeCallbacks(board.tick);super.onPause();}

 PackageManager pm;
 static long stockUntil;
 void openFireTV(){
  Intent stock=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
     .setPackage("com.amazon.tv.launcher").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
  stockUntil=android.os.SystemClock.elapsedRealtime()+4500;
  try{
   startActivity(stock);
   Toast.makeText(this,"Home  •  Dusk Home",Toast.LENGTH_LONG).show();
  }catch(ActivityNotFoundException | SecurityException ex){
   stockUntil=0;
   Toast.makeText(this,"Amazon Home is unavailable",Toast.LENGTH_SHORT).show();
  }
 }
 public static class Shortcut extends android.accessibilityservice.AccessibilityService {
  static volatile Shortcut inst;
  private long last;
  private long backDownAt;
  private final android.os.Handler backH=new android.os.Handler(android.os.Looper.getMainLooper());
  private final Runnable backUndo=()->{if(backDownAt>0){backDownAt=0;InstantHome.undoAll(Shortcut.this);}};
  private final BroadcastReceiver homePress=new BroadcastReceiver(){
   public void onReceive(Context context,Intent intent){
    if(Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(intent.getAction()) && "homekey".equals(intent.getStringExtra("reason"))){
     stockUntil=0;
     go();
    }
   }
  };
  public void onCreate(){
   super.onCreate();inst=this;
   registerReceiver(homePress,new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
  }
  public void onDestroy(){
   if(inst==this)inst=null;
   backH.removeCallbacks(backUndo);
   InstantHome.hideCover();
   unregisterReceiver(homePress);
   super.onDestroy();
  }
  private void go(){
   if(InstantHome.isPaused(this))return;
   long now=android.os.SystemClock.elapsedRealtime();
   if(now-last<450)return;
   last=now;
   InstantHome.launchFast(this);
  }
  protected boolean onKeyEvent(KeyEvent e){
   if(e.getKeyCode()==KeyEvent.KEYCODE_BACK){
    if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
     backDownAt=android.os.SystemClock.elapsedRealtime();
     backH.removeCallbacks(backUndo);
     backH.postDelayed(backUndo,InstantHome.BACK_UNDO_MS);
    }else if(e.getAction()==KeyEvent.ACTION_UP||e.isCanceled()){
     backDownAt=0;backH.removeCallbacks(backUndo);
    }
    return false;
   }
   if(e.getKeyCode()!=KeyEvent.KEYCODE_HOME)return false;
   if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)go();
   return true;
  }
  public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event){
   if(InstantHome.isPaused(this))return;
   if(android.os.SystemClock.elapsedRealtime()>=stockUntil && "com.amazon.tv.launcher".contentEquals(String.valueOf(event.getPackageName()))&&
      String.valueOf(event.getClassName()).startsWith("com.amazon.tv.launcher.ui.HomeActivity")){
    InstantHome.showCover(this);
    go();
   }
  }
  public void onInterrupt(){}
 }
 public static class Boot extends BroadcastReceiver {
  public void onReceive(Context c,Intent i){
   if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())&&c.getSharedPreferences("home",0).getBoolean("boot",true)&&!InstantHome.isPaused(c))
    c.startActivity(new Intent(c,Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }
 }
 public void onCreate(android.os.Bundle b){
  super.onCreate(b);pm=getPackageManager();pref=getSharedPreferences("home",0);
  InstantHome.recordStart(this);
  pins.addAll(Arrays.asList(pref.getString("pins",Y+","+C).split(",")));
  if(!pref.getBoolean("dusk_music_v1",false)){
   int old=pins.indexOf("org.smarttube.stable");
   try{
    pm.getApplicationInfo(M,0);
    if(old>=0&&!pins.contains(M))pins.set(old,M);
    else if(!pins.contains(M))pins.add(M);
    pref.edit().putString("pins",android.text.TextUtils.join(",",pins)).apply();
   }catch(Exception ignored){}
   pref.edit().putBoolean("dusk_music_v1",true).apply();
  }
  board=new Board();
  scene=new View(this){
   protected void onDraw(Canvas canvas){
    canvas.scale(getWidth()/1280f,getHeight()/720f);
    board.c=canvas;board.sky(wall());board.c=null;
   }
  };
  FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xff101429);
  scene.setLayerType(View.LAYER_TYPE_HARDWARE,null);root.addView(scene);root.addView(board);setContentView(root);if(wall()==walls.length)readPhoto(false,null);
 }
 protected void onNewIntent(Intent intent){super.onNewIntent(intent);pos=0;mediaFocus=false;InstantHome.hideCover();board.invalidate();} protected void onResume(){super.onResume();stockUntil=0;active=true;activeHome=this;InstantHome.hideCover();board.postDelayed(()->InstantHome.markHealthy(this),4000);refresh();board.enter();forecast();mediaSync();}
 String name(String p){
  if(p.equals(Y))return "YouTube";if(p.equals(C))return "Channels";if(p.equals(M))return "YT Music";if(p.equals(L)||p.toLowerCase(Locale.ROOT).contains("sonyliv"))return "SonyLIV";
  String cached=names.get(p);if(cached!=null)return cached;
  try{String s=pm.getApplicationLabel(pm.getApplicationInfo(p,0)).toString();names.put(p,s);return s;}catch(Exception e){return p;}
 }
 Intent launch(String p){Intent i=pm.getLeanbackLaunchIntentForPackage(p);return i==null?pm.getLaunchIntentForPackage(p):i;}
 void open(){
  try{startActivity(launch(pins.get(pos)));}catch(Exception e){Toast.makeText(this,"Install "+name(pins.get(pos))+" first",1).show();}
 }
 void save(){pref.edit().putString("pins",android.text.TextUtils.join(",",pins)).apply();board.invalidate();}
 Dialog menuDialog;
 LinearLayout menuBody;
 TextView menuHead,menuSub;
 ListView menuList;
 ArrayList<String> menuData=new ArrayList<>();
 ArrayAdapter<String> menuAdapter;
 android.graphics.drawable.GradientDrawable menuPanel,menuSel;
 LiveMenu menuSrc;
 Runnable menuBack;
 interface Pick {void at(int i);}
 interface LiveMenu {List<String> items(); void onPick(int i,Runnable refresh);}
 void closeMenu(){
  if(menuDialog!=null){menuDialog.dismiss();menuDialog=null;}
  menuSrc=null;menuBack=null;
 }
 void showSheet(String title,String hint,LiveMenu src,int sel,Runnable onBack){
  int u=Math.max(1,getResources().getDisplayMetrics().heightPixels/180);
  boolean reuse=menuDialog!=null&&menuDialog.isShowing();
  menuSrc=src;menuBack=onBack;
  menuData.clear();menuData.addAll(src.items());
  if(!reuse){
   menuDialog=new Dialog(this);menuDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
   menuBody=new LinearLayout(this);menuBody.setOrientation(LinearLayout.VERTICAL);
   menuBody.setPadding(4*u,4*u,4*u,4*u);
   menuPanel=new android.graphics.drawable.GradientDrawable();
   menuPanel.setColor(0xeb10172b);menuPanel.setCornerRadius(5*u);menuPanel.setStroke(Math.max(1,u/2),0x36ffffff);
   menuBody.setBackground(menuPanel);
   menuHead=new TextView(this);menuHead.setTextSize(20);menuHead.setTypeface(Typeface.create("sans-serif-medium",0));
   menuHead.setSingleLine(true);menuHead.setEllipsize(android.text.TextUtils.TruncateAt.END);
   menuHead.setPadding(3*u,2*u,3*u,u);menuBody.addView(menuHead);
   menuSub=new TextView(this);subStyle(menuSub,u);menuBody.addView(menuSub);
   menuList=new ListView(this);menuList.setDividerHeight(0);
   menuAdapter=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,menuData){
    public View getView(int i,View v,ViewGroup g){
     TextView t=(TextView)super.getView(i,v,g);t.setTextColor(0xfff4f7ff);t.setTextSize(15);
     t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
     t.setLayoutParams(new AbsListView.LayoutParams(-1,12*u));t.setPadding(3*u,0,3*u,0);return t;
    }
   };
   menuList.setAdapter(menuAdapter);
   menuSel=new android.graphics.drawable.GradientDrawable();
   menuSel.setCornerRadius(2.5f*u);menuList.setSelector(menuSel);
   menuBody.addView(menuList,new LinearLayout.LayoutParams(-1,0,1));
   Runnable refresh=()->{
    int keep=menuList.getSelectedItemPosition();
    menuData.clear();menuData.addAll(menuSrc.items());menuAdapter.notifyDataSetChanged();
    if(keep>=0&&keep<menuData.size())menuList.setSelection(keep);
    styleMenu(u);
   };
   menuList.setOnItemClickListener((v,b,i,l)->{if(menuSrc!=null)menuSrc.onPick(i,refresh);});
   menuDialog.setOnKeyListener((d,k,e)->{
    if(k==KeyEvent.KEYCODE_BACK&&e.getAction()==KeyEvent.ACTION_UP&&!e.isCanceled()){
     if(menuBack!=null)menuBack.run();else closeMenu();
     return true;
    }
    return k==KeyEvent.KEYCODE_BACK;
   });
   menuDialog.setOnDismissListener(d->{if(menuDialog==d){menuDialog=null;menuSrc=null;menuBack=null;}});
   menuDialog.setContentView(menuBody);
   Window w=menuDialog.getWindow();
   w.setWindowAnimations(android.R.style.Animation_Translucent);
   menuDialog.show();
   w.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
   w.setLayout(86*u,130*u);w.setDimAmount(.26f);
   WindowManager.LayoutParams lp=w.getAttributes();lp.x=6*u;w.setAttributes(lp);
   w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
   menuBody.setAlpha(0f);menuBody.setTranslationX(24f);
   menuBody.animate().alpha(1f).translationX(0f).setDuration(170).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
  }else{
   menuAdapter.notifyDataSetChanged();
   menuList.animate().cancel();
   menuList.setAlpha(0f);menuList.setTranslationX(18f);
   menuList.animate().alpha(1f).translationX(0f).setDuration(140).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
  }
  menuHead.setText(title);menuSub.setText(hint);styleMenu(u);
  if(sel>=0&&sel<menuData.size())menuList.setSelection(sel);
  menuList.requestFocus();
 }
 void subStyle(TextView s,int u){
  s.setTextSize(12.5f);s.setTextColor(0xff9eb0cf);s.setPadding(3*u,0,3*u,3*u);
 }
 void styleMenu(int u){
  menuHead.setTextColor(accent());
  menuSel.setColor((accent()&0xffffff)|0x38000000);
  menuSel.setStroke(Math.max(1,u/2),(accent()&0xffffff)|0x99000000);
 }
 void sheet(String title,String hint,List<String> rows,Pick pick){
  sheet(title,hint,rows,0,null,pick);
 }
 void sheet(String title,String hint,List<String> rows,int sel,Runnable onBack,Pick pick){
  showSheet(title,hint,new LiveMenu(){
   public List<String> items(){return rows;}
   public void onPick(int i,Runnable r){LiveMenu prev=menuSrc;pick.at(i);if(menuSrc==prev)closeMenu();}
  },sel,onBack);
 }
 boolean start(Intent in){
  if(in==null)return false;
  try{startActivity(in);return true;}catch(ActivityNotFoundException|SecurityException e){return false;}
 }
 void library(){
  if(!start(launch("com.amazon.venezia")))openFireTV();
 }
 void apps(){
  String free=android.text.format.Formatter.formatFileSize(this,android.os.Environment.getDataDirectory().getUsableSpace());
  sheet("Apps",free+" free   /   "+pins.size()+" on Home", Arrays.asList(
   "Add installed app to Home","Remove tile from Home","Get apps from Appstore","Uninstall or clear cache","All apps and games","Fire TV settings"),i->{
   switch(i){
    case 0: managePins(false);break;
    case 1: managePins(true);break;
    case 2: if(!start(new Intent("com.amazon.venezia.ade.AOA_LAUNCH").setPackage("com.amazon.venezia").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))library();break;
    case 3: if(!start(new Intent(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)))openFireTV();break;
    case 4: library();break;
    case 5: if(!start(new Intent(android.provider.Settings.ACTION_SETTINGS)))openFireTV();
   }
  });
 }
 void hide(String p){
  if(pins.size()<=1){Toast.makeText(this,"Add another tile first",0).show();return;}
  int i=pins.indexOf(p);if(i<0)return;
  pins.remove(i);if(pos>i)pos--;pos=Math.min(pos,pins.size()-1);save();
  Toast.makeText(this,"Removed from Home. App still installed.",0).show();
 }
 void managePins(boolean remove){
  ArrayList<String> list=new ArrayList<>();
  if(remove)list.addAll(pins);else{
   for(String cat:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER})
    for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat),0)){
     String p=r.activityInfo.packageName;
     if(pins.contains(p)||p.equals(getPackageName())||p.equals("com.amazon.tv.launcher")||list.contains(p))continue;
     names.put(p,r.loadLabel(pm).toString());list.add(p);
    }
   Collections.sort(list,(a,b)->name(a).compareToIgnoreCase(name(b)));
  }
  ArrayList<String> labels=new ArrayList<>();for(String p:list)labels.add(name(p));
  if(labels.isEmpty()){Toast.makeText(this,"Get an app from Appstore first",1).show();return;}
  sheet(remove?"Remove a tile":"Add to Home",remove?"Apps stay installed.":"Choose an installed app.",labels,i->{
   String p=list.get(i);
   if(remove)hide(p);
   else if(!pins.contains(p)&&launch(p)!=null){pins.add(p);pos=pins.size()-1;save();}
   else Toast.makeText(this,"App unavailable",0).show();
  });
 }
 void settingsCard(){
  showSheet("Settings","Dusk Home",new LiveMenu(){
   public List<String> items(){
    boolean boot=pref.getBoolean("boot",true);
    return Arrays.asList(
     "Personalise",
     "Apps & tiles",
     "Instant Home   ·   "+InstantHome.status(Home.this),
     "Phone companion   ·   "+(Companion.isRunning()?"Running":"Off"),
     "Sleep timer   ·   "+sleepLabel(),
     "Dusk TV languages",
     "Start on boot   ·   "+(boot?"ON":"OFF"),
     "Open Amazon Fire TV");
   }
   public void onPick(int i,Runnable r){
    if(i==0){look();return;}
    if(i==1){appsAndTiles();return;}
    if(i==2){instantHomeSheet();return;}
    if(i==3){closeMenu();Companion.showDialog(Home.this);return;}
    if(i==4){
     int cur=sleepEnd>0?Math.max(1,(int)Math.ceil((sleepEnd-System.currentTimeMillis())/60000.0)):0;
     int next=cur<=0?15:cur<=15?30:cur<=30?60:0;
     setSleep(next);r.run();return;
    }
    if(i==5){closeMenu();if(!start(new Intent("in.div.tv.LANGUAGES").setClassName(C,"in.div.tv.TV")))Toast.makeText(Home.this,"Install Dusk TV",0).show();return;}
    if(i==6){pref.edit().putBoolean("boot",!pref.getBoolean("boot",true)).apply();r.run();return;}
    if(i==7){closeMenu();openFireTV();}
   }
  },0,null);
 }
 void instantHomeSheet(){
  showSheet("Instant Home",InstantHome.status(this)+" · Hold Back 10s to undo",new LiveMenu(){
   public List<String> items(){
    boolean on=InstantHome.enabled(Home.this);
    return Arrays.asList(
     (on?"Disable":"Enable")+" Instant Home",
     "Undo setup (restore stock Home)",
     "ADB setup note (port 5555 warning)");
   }
   public void onPick(int i,Runnable r){
    if(i==0){InstantHome.setEnabled(Home.this,!InstantHome.enabled(Home.this));r.run();return;}
    if(i==1){InstantHome.undoAll(Home.this);r.run();return;}
    if(i==2){
     new AlertDialog.Builder(Home.this).setTitle("Instant Home Setup")
      .setMessage("Built-in Guard uses Accessibility Overlay + PendingIntent Alarm launch (no root, no PC required).\n\nOptional evdev helper requires ADB debugging ON (Settings > My Fire TV > Developer Options > ADB Debugging).\n\nWARNING: ADB debugging opens port 5555 on your LAN — use on trusted home Wi-Fi only.\n\nCrash guard auto-pauses for 1h after 3 crashes in 5 min. Hold Back 10s anytime for emergency undo.")
      .setPositiveButton("OK",null).show();
    }
   }
  },0,this::settingsCard);
 }
 void appsAndTiles(){
  String free=android.text.format.Formatter.formatFileSize(this,android.os.Environment.getDataDirectory().getUsableSpace());
  sheet("Apps & tiles",free+" free   ·   "+pins.size()+" on Home",Arrays.asList(
   "Add app to Home",
   "Move or hide tiles",
   "Restore default layout",
   "All Fire TV apps"),0,this::settingsCard,i->{
   if(i==0)managePins(false);
   if(i==1)editTile();
   if(i==2){pins.clear();pins.add(Y);pins.add(C);pos=0;refresh();save();appsAndTiles();}
   if(i==3)library();
  });
 }
 void editTile(){
  ArrayList<String> list=new ArrayList<>();
  for(String pkg:pins)list.add(name(pkg));
  sheet("Edit tiles","Choose an app",list,index->{
   String pkg=pins.get(index);
   ArrayList<String> ops=new ArrayList<>();
   if(index>0){ops.add("Move to front");ops.add("Move left");}
   if(index+1<pins.size())ops.add("Move right");
   if(pins.size()>1)ops.add("Hide from Home");else ops.add("Add another app");
   sheet(name(pkg),"Edit tile",ops,i->{
    int from=pins.indexOf(pkg);if(from<0)return;
    switch(ops.get(i)){
     case "Move to front":pins.remove(from);pins.add(0,pkg);pos=0;break;
     case "Move left":Collections.swap(pins,from,from-1);pos=from-1;break;
     case "Move right":Collections.swap(pins,from,from+1);pos=from+1;break;
     case "Hide from Home":hide(pkg);return;
     default:managePins(false);return;
    }save();
   });
  });
 }
 void edit(){
  boolean boot=pref.getBoolean("boot",true);
  sheet("Edit Home","Dusk Home",Arrays.asList("Open Amazon Fire TV","Manage apps","Move or hide tiles","Personalise","Start on boot   "+(boot?"ON":"OFF"),"Restore layout","Device settings"),i->{
   switch(i){
    case 0:openFireTV();return;
    case 1:apps();return;
    case 2:editTile();return;
    case 3:look();return;
    case 4:pref.edit().putBoolean("boot",!boot).apply();break;
    case 5:pins.clear();pins.add(Y);pins.add(C);pos=0;refresh();break;
    case 6:if(!start(new Intent(android.provider.Settings.ACTION_SETTINGS)))openFireTV();return;
   }save();
  });
 }
 public boolean onKeyDown(int k,KeyEvent e){
  if(k==82){if(e.getRepeatCount()==0)settingsCard();return true;}
  if(mediaFocus&&!shown("media"))mediaFocus=false;
  if(mediaFocus){
   if(k==21||k==22){mediaBtn=Math.max(0,Math.min(2,mediaBtn+(k==21?-1:1)));board.invalidate();return true;}
   if(k==20){mediaFocus=false;board.invalidate();return true;}
   if(k==19)return true;
   if(k==23||k==66){if(e.getRepeatCount()==0)mediaSend(mediaBtn);return true;}
   return true;
  }
  if(k==21||k==22){
   int next=Math.max(0,Math.min(pins.size(),pos+(k==21?-1:1)));
   if(pos!=next){board.move(next);}return true;
  }
  boolean settings=pos==pins.size();
  if(k==19){if(e.getRepeatCount()==0&&shown("media")){mediaFocus=true;board.invalidate();}return true;}
  if(k==20)return true;
  if(k==23||k==66){if(e.getRepeatCount()==0){if(settings)settingsCard();else open();}return true;}
  return super.onKeyDown(k,e);
 }
 public void onBackPressed(){if(mediaFocus){mediaFocus=false;board.invalidate();return;}pos=0;board.invalidate();}
 final String[] walls={"Alpine glow","Northern lights","Blue hour","Ember dunes","Silk waves","Classic Dusk","Classic teal","Classic midnight"};
 final String[] styles={"Crystal","Rose quartz","Polar blue","Graphite"};
 final int[] accents={0xff97ffe7,0xffffc7df,0xffa7dfff,0xffeeeeff};
 int accent(){return accents[pref.getInt("glass",0)];}
 int wall(){return pref.getInt("wall",pref.getInt("theme",0)==0?0:5+pref.getInt("theme",0));}
 Bitmap custom;
 boolean shown(String k){return pref.getBoolean(k,true);}
 final String[] mediaModes={"Compact","Vertical","Horizontal"};
 final String[] mediaBackdrops={"Liquid","Clear","Velvet","Mist"};
 int mediaMode(){return pref.contains("mediaMode")?pref.getInt("mediaMode",2):(pref.getBoolean("mediaExpand",false)?1:0);}
 int mediaBackdrop(){return pref.getInt("mediaBackdrop",0);}
 boolean cardSub(){return pref.getBoolean("subtitles",false);}
 void look(){
  showSheet("Personalise","Live preview · Back to return",new LiveMenu(){
   public List<String> items(){
    return Arrays.asList(
     "Wallpaper   ·   "+(wall()==walls.length?"My photo":walls[wall()]),
     "Glass theme   ·   "+styles[pref.getInt("glass",0)],
     "Clock, date & weather",
     "Media player   ·   "+(shown("media")?"On":"Off"),
     "Media style   ·   "+mediaModes[mediaMode()],
     "Media backdrop   ·   "+mediaBackdrops[mediaBackdrop()],
     "Card subtitles   ·   "+(cardSub()?"On":"Off"),
     "Motion   ·   "+(shown("motion")?"On":"Off"));
   }
   public void onPick(int i,Runnable r){
    if(i==0){wallpapers();return;}
    if(i==1){glassThemes();return;}
    if(i==2){widgets();return;}
    if(i==3){boolean on=!shown("media");pref.edit().putBoolean("media",on).apply();if(!on)mediaFocus=false;board.invalidate();r.run();return;}
    if(i==4){pref.edit().putInt("mediaMode",(mediaMode()+1)%mediaModes.length).apply();board.invalidate();r.run();return;}
    if(i==5){pref.edit().putInt("mediaBackdrop",(mediaBackdrop()+1)%mediaBackdrops.length).apply();board.invalidate();r.run();return;}
    if(i==6){pref.edit().putBoolean("subtitles",!cardSub()).apply();board.invalidate();r.run();return;}
    if(i==7){pref.edit().putBoolean("motion",!shown("motion")).apply();board.enter();r.run();}
   }
  },0,this::settingsCard);
 }
 void glassThemes(){
  showSheet("Glass theme","Tap to preview · Back to return",new LiveMenu(){
   public List<String> items(){
    ArrayList<String> list=new ArrayList<>();
    int cur=pref.getInt("glass",0);
    for(int i=0;i<styles.length;i++)list.add(styles[i]+(i==cur?"   ✓":""));
    return list;
   }
   public void onPick(int i,Runnable r){
    pref.edit().putInt("glass",i).apply();board.enter();r.run();
   }
  },pref.getInt("glass",0),this::look);
 }
 void wallpaper(int i){
  pref.edit().putInt("wall",i).apply();scene.invalidate();board.enter();
 }
 void wallpapers(){
  showSheet("Wallpaper","Tap to preview · Back to return",new LiveMenu(){
   public List<String> items(){
    ArrayList<String> choices=new ArrayList<>(Arrays.asList(walls));
    choices.add("My photo");int act=wall();choices.set(act,choices.get(act)+"   ✓");
    return choices;
   }
   public void onPick(int i,Runnable r){
    if(i==walls.length){readPhoto(true,r);return;}
    custom=null;wallpaper(i);r.run();
   }
  },wall(),this::look);
 }
 void readPhoto(boolean select,Runnable onDone){
  java.io.File photo=new java.io.File(getExternalFilesDir(null),"wallpaper.jpg");
  new Thread(()->{
   Bitmap result=null;
   try{
    BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
    BitmapFactory.decodeFile(photo.getPath(),o);
    o.inJustDecodeBounds=false;o.inSampleSize=1;
    while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>2048)o.inSampleSize*=2;
    result=BitmapFactory.decodeFile(photo.getPath(),o);
   }catch(Exception ignored){}
   Bitmap b=result;
   runOnUiThread(()->{
    if(isDestroyed()||(!select&&wall()!=walls.length))return;
    if(b==null){if(select)sheet("My photo","Copy a JPG from your PC to\nAndroid/data/in.div.home/files/wallpaper.jpg\nThen select My photo again.",Arrays.asList("OK"),j->{});return;}
    custom=b;wallpaper(walls.length);if(onDone!=null)onDone.run();
   });
  }).start();
 }
 String city(){return pref.getString("city","Ahmedabad");}
 String coords(){return pref.getString("coords","23.0225,72.5714");}
 void widgets(){
  String[] keys={"clock","date","weather"};
  showSheet("Widgets","Weather by Open-Meteo",new LiveMenu(){
   public List<String> items(){
    ArrayList<String> rows=new ArrayList<>();
    for(String k:keys)rows.add(Character.toUpperCase(k.charAt(0))+k.substring(1)+"   ·   "+(shown(k)?"On":"Off"));
    rows.add("City   ·   "+city());rows.add("Refresh weather");
    return rows;
   }
   public void onPick(int i,Runnable r){
    if(i<3){pref.edit().putBoolean(keys[i],!shown(keys[i])).apply();board.invalidate();if(i==2)forecast();r.run();}
    if(i==3)searchCity();
    if(i==4){pref.edit().putBoolean("weather",true).apply();retry=0;pref.edit().remove("updated").apply();forecast();board.invalidate();r.run();}
   }
  },0,this::look);
 }
 org.json.JSONObject json(String url)throws Exception{
  java.net.HttpURLConnection h=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
  h.setConnectTimeout(7000);h.setReadTimeout(8000);
  try(java.util.Scanner sc=new java.util.Scanner(h.getInputStream(),"UTF-8")){
   return new org.json.JSONObject(sc.useDelimiter("\\A").next());
  }finally{h.disconnect();}
 }
 void searchCity(){
  EditText field=new EditText(this);field.setSingleLine();field.setHint("City name");
  new AlertDialog.Builder(this).setTitle("Find a city").setView(field).setNegativeButton("Cancel",null).setPositiveButton("Search",(d,v)->{
   String q=field.getText().toString().trim();if(q.isEmpty())return;
   new Thread(()->{
    ArrayList<String> names=new ArrayList<>(),points=new ArrayList<>(),titles=new ArrayList<>();
    try{
     org.json.JSONArray matches=json("https://geocoding-api.open-meteo.com/v1/search?count=6&name="+java.net.URLEncoder.encode(q,"UTF-8")).getJSONArray("results");
     for(int j=0;j<matches.length();j++){
      org.json.JSONObject m=matches.getJSONObject(j);
      points.add(m.getDouble("latitude")+","+m.getDouble("longitude"));
      names.add(m.getString("name"));titles.add(m.getString("name")+" · "+m.optString("admin1")+" "+m.optString("country_code"));
     }
    }catch(Exception ignored){}
    runOnUiThread(()->{
     if(isFinishing()||isDestroyed()||!active)return;
     if(titles.isEmpty()){Toast.makeText(this,"No results. Check spelling or connection.",1).show();return;}
     sheet("City","Open-Meteo · GeoNames",titles,j->{
      pref.edit().putString("city",names.get(j)).putString("coords",points.get(j)).putBoolean("weather",true).remove("updated").apply();
      retry=0;board.invalidate();forecast();
     });
    });
   }).start();
  }).show();
 }
 long retry;boolean active,busy;
 long age(){return System.currentTimeMillis()-pref.getLong("updated",0);}
 void forecast(){
  if(!active||busy||!shown("weather")||(age()>=0&&age()<1800000)||android.os.SystemClock.elapsedRealtime()<retry)return;
  busy=true;String where=coords();
  new Thread(()->{
   try{
    String[] ll=where.split(",");
    org.json.JSONObject now=json("https://api.open-meteo.com/v1/forecast?latitude="+ll[0]+"&longitude="+ll[1]+"&current=temperature_2m,weather_code,is_day").getJSONObject("current");
    int temp=(int)Math.round(now.getDouble("temperature_2m")),code=now.getInt("weather_code"),day=now.getInt("is_day");
    if(coords().equals(where))pref.edit().putInt("degrees",temp).putInt("condition",code).putInt("day",day).putLong("updated",System.currentTimeMillis()).apply();
   }catch(Exception ignored){}
   runOnUiThread(()->{busy=false;if(isDestroyed())return;if(!coords().equals(where)){forecast();return;}retry=android.os.SystemClock.elapsedRealtime()+300000;board.invalidate();});
  }).start();
 }
 class Board extends View{
  Paint p=new Paint(3);Canvas c;
  final Runnable tick=()->{forecast();invalidate();}; protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();} Board(){super(Home.this);}
  void label(String s,float x,float y,float sz,int col,boolean bold){
   p.setColor(col);p.setTextSize(sz);p.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));c.drawText(s,x,y,p);
  }
  void box(float x,float y,float w,float h,float r,int col){p.setColor(col);c.drawRoundRect(x,y,x+w,y+h,r,r,p);}
  void fade(float a,float b,int... colors){
   p.setShader(new LinearGradient(0,a,0,b,colors,null,Shader.TileMode.CLAMP));c.drawRect(0,0,1280,720,p);p.setShader(null);
  }
  void sky(int t){
   if(t==walls.length&&custom!=null){
    float s=Math.max(1280f/custom.getWidth(),720f/custom.getHeight());
    float w=custom.getWidth()*s,h=custom.getHeight()*s;
    c.drawBitmap(custom,null,new RectF(640-w/2,360-h/2,640+w/2,360+h/2),p);
    fade(0,720,0xa5091021,0x2207101a,0xb4071023);return;
   }
   if(t>=5){classic(t==walls.length?0:t-5);return;}
   int[][] palette={{0xff16142e,0xff724872,0xffee8890,0xffffc681},{0xff06122b,0xff12345a,0xff168781,0xff88efc3},{0xff050c26,0xff273a78,0xff798ff4,0xffffbfda},{0xff351429,0xff973e48,0xfffd8746,0xffffd695},{0xff090c26,0xff3f2b77,0xff20427e,0xff0b1029}};
   fade(0,t==4?720:370,palette[t]);
   Random r=new Random(71);
   if(t==4){
    for(int i=0;i<11;i++){
     Path wave=new Path();wave.moveTo(-10,320+i*14);wave.cubicTo(510,750-i*42,790,-230+i*31,1320,220+i*31);wave.lineTo(1320,740);wave.lineTo(-10,740);wave.close();
     p.setShader(new LinearGradient(180,460,1080,190,new int[]{0x90051543,0x835141d1,0x4145eaea,0x87b18bff},null,Shader.TileMode.CLAMP));c.drawPath(wave,p);p.setShader(null);
     p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0x40ffffff);c.drawPath(wave,p);p.setStyle(Paint.Style.FILL);
    }
   }else{
    for(int i=0;i<170;i++){p.setColor((r.nextInt(144)+25)<<24|0xffffff);c.drawCircle(r.nextInt(1280),r.nextInt(230),r.nextFloat()+.3f,p);}
    if(t==1)for(int x=0;x<1280;x+=3){
     float y=(float)(143+70*Math.cos(x*.006)+28*Math.sin(x*.009));
     p.setShader(new LinearGradient(0,y-160-r.nextInt(60),0,y+45,new int[]{0x008257fd,0x504dedde,0x9685ffbc,0x0048e6ff},null,Shader.TileMode.CLAMP));
     c.drawRect(x,0,x+3,y+45,p);
    }
    int sun=t==1||t==2?0xffd9ffff:0xffffefbe;
    p.setShader(new RadialGradient(856,242,254,(sun&0xffffff)|0x78ffffff,sun&0xffffff,Shader.TileMode.CLAMP));c.drawCircle(856,242,254,p);p.setShader(null);
    p.setColor(sun);c.drawCircle(856,242,t==0?58:35,p);
    for(int j=0;j<4;j++){
     Path ridge=new Path();ridge.moveTo(0,380);
     float drift=0;
     for(int x=0;x<=1282;x+=2){
      drift=drift*.94f+(r.nextFloat()-.5f)*4;
      float y=(float)(302+j*19+Math.sin(x*.009+j*2)*27+Math.cos(x*.017+j)*12+drift-Math.pow(Math.abs(x-820)/830.,2)*85);
      if(t==3)y=(float)(280+j*37+Math.sin(x*.007+j*1.7)*43);
      ridge.lineTo(x,y);
     }
     ridge.lineTo(1282,380);ridge.close();
     p.setColor((new int[]{0x53000000,0x88000000,0xbb000000,0xee000000}[j])|(t==3?0x57152a:t==1?0x092639:0x24183f));c.drawPath(ridge,p);
    }
    p.setShader(new LinearGradient(0,377,0,665,palette[t][1],0xff071026,Shader.TileMode.CLAMP));c.drawRect(0,377,1280,720,p);p.setShader(null);
    p.setShader(new RadialGradient(856,373,470,palette[t][3],0x00ff9e88,Shader.TileMode.CLAMP));c.drawRect(0,377,1280,720,p);p.setShader(null);
    for(int i=0;i<1160;i++){
     float y=377+r.nextFloat()*270,x=r.nextInt(1280);
     p.setColor(Math.abs(x-856)<25+(y-377)*.58?0x68fff4cf:0x24111334);c.drawRect(x,y,x+r.nextInt(55),y+1.6f,p);
    }
    if(t!=3)for(int side=0;side<2;side++){
     c.save();if(side==1){c.translate(1280,0);c.scale(-1,1);}
     Path bank=new Path();bank.moveTo(0,720);
     p.setColor(0xff0b1228);
     for(int x=0;x<644;x+=7){
      float u=Math.min(1f,x/640f);
      float h=(float)(Math.pow(1-u,1.7)*(120+r.nextInt(118)))+6;
      float y=440+288*u*u;bank.lineTo(x,y);
      for(int k=0;k<6;k++){
       float a=y-h+k*h*.13f,b=h*(.047f+.017f*k);
       Path pine=new Path();pine.moveTo(x,a);pine.lineTo(x-b,a+h*.29f);pine.lineTo(x,a+h*.23f);pine.lineTo(x+b,a+h*.29f);pine.close();c.drawPath(pine,p);
      }
     }
     bank.lineTo(644,728);bank.lineTo(644,720);bank.close();c.drawPath(bank,p);
     c.restore();
    }
   }
   fade(0,720,0x49071124,0x00071124,0x00071124,0x90081024,0xee080d1c);
  }
  long began,changed;int previous=-1;
  void enter(){began=android.os.SystemClock.uptimeMillis();previous=-1;invalidate();}
  void move(int next){previous=pos;pos=next;changed=android.os.SystemClock.uptimeMillis();invalidate();}
  float ease(long start,float duration){
   float t=shown("motion")?Math.min(1,(android.os.SystemClock.uptimeMillis()-start)/duration):1;
   return 1-(1-t)*(1-t)*(1-t);
  }
  void weather(){
   boolean valid=age()>=0&&age()<10800000;
   int code=pref.getInt("condition",0);
   String info=valid?pref.getInt("degrees",0)+"°C":busy?"…":"—";
   String place=city();
   if(place.length()>17)place=place.substring(0,16)+"…";
   String desc=code==0?"Clear":code<=2?"Partly cloudy":code==3?"Cloudy":code<=48?"Fog":code<71?"Rain":code<80?"Snow":code<95?"Showers":"Storm";
   String line=place+"  ·  "+(valid?(age()>3600000?"Saved":desc):busy?"Updating":"Unavailable");
   p.setTypeface(Typeface.DEFAULT);p.setTextSize(21);
   float lw=p.measureText(line);
   label(line,1200-lw,155,21,0xfff1eefb,false);
   p.setColor(online()?0xff68e89e:0xffe86b6b);c.drawCircle(1200-lw-14,148,4.2f,p);
   if(sleepEnd>System.currentTimeMillis()){
    String sb="Sleep "+sleepLabel();p.setTextSize(13.5f);float sw=p.measureText(sb)+20;
    box(1200-sw,168,sw,24,12,0x44000000);
    label(sb,1200-sw+10,184.5f,13.5f,0xffffd281,true);
   }
   p.setTypeface(Typeface.create("sans-serif-medium",0));p.setTextSize(44);float x=1200-p.measureText(info);
   label(info,x,117,44,Color.WHITE,true);
   if(!valid)return;
   c.save();c.translate(x-42,100);
   if(code<=2){
    if(pref.getInt("day",1)==1){
     p.setColor(0xffffd281);c.drawCircle(0,-4,13,p);
     for(int i=0;i<8;i++){c.rotate(45,0,-4);box(-1.5f,-27,3,6,2,0xffffd281);}
    }else{
     Path moon=new Path(),cut=new Path();moon.addCircle(0,-4,18,Path.Direction.CW);cut.addCircle(8,-11,16,Path.Direction.CW);moon.op(cut,Path.Op.DIFFERENCE);p.setColor(0xffffedbd);c.drawPath(moon,p);
    }
   }
   if(code>0){box(-21,0,46,16,8,0xffebf4ff);c.drawCircle(4,0,13,p);c.drawCircle(-9,4,9,p);if(code>48)for(int i=-1;i<=1;i++)box(i*10,19,3,7,2,0xff9adfff);}
   c.restore();
  }
  void classic(int t){
   int[][] pal={{0xff131733,0xff755587,0xffffa177},{0xff061a30,0xff186073,0xff73e3c4},{0xff090b14,0xff252c42,0xff7d91ba}};
   p.setShader(new LinearGradient(0,0,0,430,pal[t],null,Shader.TileMode.CLAMP));c.drawRect(0,0,1280,720,p);p.setShader(null);
   Random r=new Random(11);p.setColor(0x99ffffff);
   for(int i=0;i<98;i++)c.drawCircle(r.nextInt(1280),r.nextInt(250),r.nextFloat()+.25f,p);
   p.setShader(new RadialGradient(895,305,320,0x66ffdb98,0x00ffdb98,Shader.TileMode.CLAMP));c.drawCircle(895,305,320,p);p.setShader(null);
   p.setColor(0xffffedce);c.drawCircle(895,305,67,p);
   for(int j=0;j<5;j++){
    Path path=new Path();path.moveTo(0,720);
    for(int x=0;x<=1290;x+=6){
     double h=310+j*46+Math.sin(x*.006+j*1.9)*43+Math.cos(x*.012+j)*17+Math.sin(x*.04+j)*5+r.nextFloat()*3;
     path.lineTo(x,(float)h);
    }path.lineTo(1290,720);path.close();p.setColor(new int[]{0x60503463,0x99543961,0xdd302844,0xff191b35,0xff0d1124}[j]);c.drawPath(path,p);
   }
   p.setShader(new LinearGradient(0,280,0,612,0x00091020,0xff090e1b,Shader.TileMode.CLAMP));c.drawRect(0,280,1280,720,p);p.setShader(null);
  }
  public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);removeCallbacks(tick);if(f)invalidate();}
  protected void onDraw(Canvas canvas){
   c=canvas;c.scale(getWidth()/1280f,getHeight()/720f);
   int white=0xffffffff;
   Date now=new Date();
   if(shown("clock")){
    boolean full=DateFormat.is24HourFormat(Home.this);
    String time=new java.text.SimpleDateFormat(full?"HH:mm":"h:mm",Locale.ENGLISH).format(now);
    p.setTypeface(Typeface.create("sans-serif-light",0));p.setTextSize(104);p.setColor(white);
    c.drawText(time,76,151,p);float end=p.measureText(time)+93;
    if(!full)label(new java.text.SimpleDateFormat("a",Locale.ENGLISH).format(now),end,149,27,white,true);
   }
   if(shown("date"))label(new java.text.SimpleDateFormat("EEEE, d MMMM",Locale.ENGLISH).format(now),82,shown("clock")?195:105,26,0xfff3efff,false);
   if(shown("weather"))weather();
   float slide=ease(changed,205);
   boolean animating=slide<1;
   if(shown("motion")&&wall()<5){
    double mt=System.currentTimeMillis()*0.0022;
    for(int i=0;i<22;i++){
     float sx=(i*173+57)%1240+20,sy=(i*61+29)%220+16;
     int al=(int)(44+68*(0.5+0.5*Math.sin(mt+i*1.7)));
     p.setColor((al<<24)|0xffffff);c.drawCircle(sx,sy,(i%3==0)?1.8f:1.1f,p);
    }
    animating=true;
   }
   int n=Math.min(4,pins.size()),first=Math.max(0,Math.min(pos-1,pins.size()-n));
   float cw=n<=2?310:n==3?300:258,ch=152,gap=n<=2?344:n==3?330:286;
   for(int i=0;i<n;i++){
    int index=i+first;String id=pins.get(index);boolean focus=!mediaFocus&&index==pos;
    boolean sony=id.equals(L)||id.toLowerCase(Locale.ROOT).contains("sonyliv");
    boolean ytm=id.equals(M)||id.toLowerCase(Locale.ROOT).contains("youtube.music")||id.toLowerCase(Locale.ROOT).contains("music");
    float intro=ease(began,310+i*65);
    float f=focus?slide:(!mediaFocus&&index==previous)?1-slide:0;
    if(previous==-1)f=focus?1:0;
    animating|=intro<1;
    float x=640+(i-(n-1)*.5f)*gap,y=548-10*f+48*(1-intro);
    c.save();float scale=.94f+.04f*intro+.065f*f;c.scale(scale,scale,x,y);
    int tone=new int[]{0x66243358,0x73692745,0x75214785,0xb8151520}[pref.getInt("glass",0)];
    box(x-cw/2,y-ch/2+8,cw,ch,26,f>0?0x66000612:0x40000612);
    box(x-cw/2,y-ch/2,cw,ch,26,tone);
    int aura=id.equals(Home.Y)||ytm?0x00fa0032:sony?0x00c84bff:(accent()&0xffffff);
    p.setShader(new RadialGradient(x-cw*.26f,y,cw*.6f,((int)(34+f*38)<<24)|aura,0,Shader.TileMode.CLAMP));
    box(x-cw/2,y-ch/2,cw,ch,26,white);p.setShader(null);
    p.setShader(new LinearGradient(x-cw/2,y-ch/2,x+cw/2,y+ch/2,(int)(36+f*36)<<24|0xffffff,0x14ffffff,Shader.TileMode.CLAMP));
    box(x-cw/2,y-ch/2,cw,ch,26,white);p.setShader(null);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(f>0?2.6f:1.3f);
    box(x-cw/2,y-ch/2,cw,ch,26,f>0?((int)(80+155*f)<<24|0xffffff):0x3dffffff);
    if(f>0){
     p.setStrokeWidth(8);box(x-cw/2-4,y-ch/2-4,cw+8,ch+8,30,(int)(44*f)<<24|(accent()&0xffffff));
    }
    p.setStyle(Paint.Style.FILL);
    boolean subOn=cardSub();
    if(n<=3){
     if(id.equals(Home.Y)){
      box(x-116,y-23,64,46,14,0xf2fa0032);
      Path tri=new Path();tri.moveTo(x-89,y-10);tri.lineTo(x-71,y);tri.lineTo(x-89,y+10);tri.close();p.setColor(white);c.drawPath(tri,p);
      label("YouTube",x-34,subOn?y+2:y+10,27,white,true);
      if(subOn)label("Videos & Music",x-34,y+24,14.5f,0xb0ebf2ff,false);
     }else if(id.equals(C)){
      box(x-116,y-25,64,50,15,0x1affffff);
      p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.5f);box(x-103,y-14,38,25,5,accent());p.setStyle(Paint.Style.FILL);box(x-96,y+16,24,3,1.5f,accent());
      label("Channels",x-34,subOn?y+2:y+10,27,white,true);
      if(subOn){p.setColor(accent());c.drawCircle(x-28,y+19,4,p);label("Dusk TV · Live",x-17,y+24,14.5f,0xb8ebf2ff,false);}
     }else if(sony){
      box(x-116,y-25,64,50,15,0x1affffff);
      try{android.graphics.drawable.Drawable icon=icons.get(id);if(icon==null){icon=pm.getApplicationIcon(id);icons.put(id,icon);}icon.setBounds((int)x-106,(int)y-22,(int)x-62,(int)y+22);icon.draw(c);}catch(Exception ignored){}
      label("SonyLIV",x-34,subOn?y+2:y+10,27,white,true);
      if(subOn)label("Shows & Sports",x-34,y+24,14.5f,0xb8ebf2ff,false);
     }else if(ytm){
      box(x-104,y-23,56,46,13,0x1affffff);
      p.setColor(0xf2fa0032);c.drawCircle(x-76,y,18,p);
      p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(white);c.drawCircle(x-76,y,11.5f,p);
      p.setStyle(Paint.Style.FILL);Path tri=new Path();tri.moveTo(x-79.5f,y-5.5f);tri.lineTo(x-70,y);tri.lineTo(x-79.5f,y+5.5f);tri.close();c.drawPath(tri,p);
      label("YT Music",x-34,subOn?y+2:y+8,22,white,true);
      if(subOn)label("Music & Audio",x-34,y+22,13,0xb0ebf2ff,false);
     }else{
      box(x-116,y-25,64,50,15,0x1affffff);
      try{android.graphics.drawable.Drawable icon=icons.get(id);if(icon==null){icon=pm.getApplicationIcon(id);icons.put(id,icon);}icon.setBounds((int)x-106,(int)y-22,(int)x-62,(int)y+22);icon.draw(c);}catch(Exception ignored){}
      p.setTextSize(25);String l=name(id);while(p.measureText(l)>158)l=l.substring(0,l.length()-1);label(l,x-34,subOn?y+2:y+9,25,white,true);
      if(subOn)label(ytm?"Music & Audio":"Installed app",x-34,y+24,14.5f,0xa8ebf2ff,false);
     }
    }else{
     if(id.equals(Home.Y)){
      box(x-104,y-21,56,42,12,0xf2fa0032);Path tri=new Path();tri.moveTo(x-81,y-9);tri.lineTo(x-65,y);tri.lineTo(x-81,y+9);tri.close();p.setColor(white);c.drawPath(tri,p);
      label("YouTube",x-34,subOn?y+2:y+8,23,white,true);
      if(subOn)label("Videos & Music",x-34,y+22,13,0xb0ebf2ff,false);
     }else if(id.equals(C)){
      box(x-104,y-23,56,46,13,0x1affffff);
      p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);box(x-93,y-13,34,22,4,accent());p.setStyle(Paint.Style.FILL);box(x-87,y+13,22,2.5f,1,accent());
      label("Channels",x-34,subOn?y+2:y+8,23,white,true);
      if(subOn){p.setColor(accent());c.drawCircle(x-28,y+17,3.5f,p);label("Dusk TV · Live",x-18,y+22,13,0xb8ebf2ff,false);}
     }else if(ytm){
      box(x-104,y-23,56,46,13,0x1affffff);
      p.setColor(0xf2fa0032);c.drawCircle(x-76,y,18,p);
      p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(white);c.drawCircle(x-76,y,11.5f,p);
      p.setStyle(Paint.Style.FILL);Path tri=new Path();tri.moveTo(x-79.5f,y-5.5f);tri.lineTo(x-70,y);tri.lineTo(x-79.5f,y+5.5f);tri.close();c.drawPath(tri,p);
      label("YT Music",x-34,subOn?y+2:y+8,22,white,true);
      if(subOn)label("Music & Audio",x-34,y+22,13,0xb0ebf2ff,false);
     }else{
      box(x-104,y-23,56,46,13,0x1affffff);
      try{android.graphics.drawable.Drawable icon=icons.get(id);if(icon==null){icon=pm.getApplicationIcon(id);icons.put(id,icon);}icon.setBounds((int)x-96,(int)y-20,(int)x-56,(int)y+20);icon.draw(c);}catch(Exception ignored){}
      p.setTextSize(22);String l=name(id);while(p.measureText(l)>136)l=l.substring(0,l.length()-1);label(l,x-34,subOn?y+2:y+8,22,white,true);
      if(subOn)label(sony?"Shows & Sports":ytm?"Music & Audio":"Installed app",x-34,y+22,13,0xb0ebf2ff,false);
     }
    }
    c.restore();
   }
   if(shown("media")){
    int mm=mediaMode(),mb=mediaBackdrop();
    if(mm==2){
     float mw=492,mh=166,mx=640-mw/2,my=252;
     drawMediaBox(mx,my,mw,mh,28,mb);
     if(mediaPlaying){discAngle=(discAngle+1.4f)%360f;animating=true;}
     drawTurntable(mx+84,my+mh/2,62);
     String mt=mediaTitle.isEmpty()?(mediaPlaying?"Music playing":"No active media"):mediaTitle;
     p.setTextSize(21);p.setTypeface(Typeface.create("sans-serif-medium",0));
     while(p.measureText(mt)>mw-206)mt=mt.substring(0,mt.length()-1);
     if(mb==1)p.setShadowLayer(6,0,2,0xbb000000);
     boolean hasNext=!mediaNext.isEmpty();
     label(mt,mx+184,my+(hasNext?40:52),21,white,true);
     if(!mediaSub.isEmpty()){
      String ms=mediaSub;p.setTextSize(14);p.setTypeface(Typeface.DEFAULT);
      while(p.measureText(ms)>mw-206)ms=ms.substring(0,ms.length()-1);
      label(ms,mx+184,my+(hasNext?62:75),14,0xd8ebf2ff,false);
     }
     if(hasNext){
      String nx="UP NEXT · "+mediaNext;p.setTextSize(12.5f);p.setTypeface(Typeface.DEFAULT);
      while(p.measureText(nx)>mw-206)nx=nx.substring(0,nx.length()-1);
      label(nx,mx+184,my+82,12.5f,0xccffd281,false);
     }
     p.setShadowLayer(0,0,0,0);
     float py=my+(hasNext?96:92);
     box(mx+184,py,260,3.5f,2,0x33ffffff);
     if(mediaDur>0&&mediaPos>0){
      float pct=Math.min(1f,mediaPos/(float)mediaDur);
      box(mx+184,py,Math.max(8,260*pct),3.5f,2,accent());
     }
     for(int b=0;b<3;b++)drawMediaBtn(mx+206+b*54,my+(hasNext?130:128),b,mediaFocus&&mediaBtn==b);
    }else if(mm==1){
     float mw=292,mh=252,mx=640-mw/2,my=172;
     drawMediaBox(mx,my,mw,mh,28,mb);
     if(mediaPlaying){discAngle=(discAngle+1.4f)%360f;animating=true;}
     boolean hasNext=!mediaNext.isEmpty();
     drawTurntable(640,my+(hasNext?70:74),58);
     String mt=mediaTitle.isEmpty()?(mediaPlaying?"Music playing":"No active media"):mediaTitle;
     p.setTextSize(18.5f);p.setTypeface(Typeface.create("sans-serif-medium",0));
     while(p.measureText(mt)>mw-40)mt=mt.substring(0,mt.length()-1);
     if(mb==1)p.setShadowLayer(6,0,2,0xbb000000);
     label(mt,640-p.measureText(mt)/2,my+(hasNext?150:160),18.5f,white,true);
     if(!mediaSub.isEmpty()){
      String ms=mediaSub;p.setTextSize(13);p.setTypeface(Typeface.DEFAULT);
      while(p.measureText(ms)>mw-44)ms=ms.substring(0,ms.length()-1);
      label(ms,640-p.measureText(ms)/2,my+(hasNext?169:180),13,0xd0dce6f8,false);
     }
     if(hasNext){
      String nx="Next: "+mediaNext;p.setTextSize(11.5f);p.setTypeface(Typeface.DEFAULT);
      while(p.measureText(nx)>mw-44)nx=nx.substring(0,nx.length()-1);
      label(nx,640-p.measureText(nx)/2,my+188,11.5f,0xccffd281,false);
     }
     p.setShadowLayer(0,0,0,0);
     for(int b=0;b<3;b++)drawMediaBtn(640+(b-1)*56,my+(hasNext?221:216),b,mediaFocus&&mediaBtn==b);
    }else{
     float mw=500,mh=54,mx=640-mw/2,my=372;
     drawMediaBox(mx,my,mw,mh,27,mb);
     float ax=mx+10,ay=my+9,as=36;
     box(ax,ay,as,as,18,0x1affffff);
     if(mediaArt!=null){
      int aw=mediaArt.getWidth(),ah=mediaArt.getHeight();
      int side=(aw*3==ah*4)?Math.min(aw,(int)(ah*0.75f)):Math.min(aw,ah);
      Rect src=new Rect((aw-side)/2,(ah-side)/2,(aw+side)/2,(ah+side)/2);
      c.save();Path clip=new Path();clip.addRoundRect(ax,ay,ax+as,ay+as,18,18,Path.Direction.CW);c.clipPath(clip);
      c.drawBitmap(mediaArt,src,new RectF(ax,ay,ax+as,ay+as),p);c.restore();
     }else{
      p.setColor(mediaPlaying?accent():0xffb8c5dc);
      c.drawCircle(mx+24,my+32,4.5f,p);c.drawRect(mx+27,my+17,mx+30,my+32,p);c.drawRect(mx+27,my+17,mx+35,my+21,p);
     }
     String mt=mediaTitle.isEmpty()?(mediaPlaying?"Music playing":"Media"):mediaTitle;
     p.setTextSize(15.5f);p.setTypeface(Typeface.create("sans-serif-medium",0));
     while(p.measureText(mt)>270)mt=mt.substring(0,mt.length()-1);
     if(mb==1)p.setShadowLayer(5,0,1.5f,0xbb000000);
     label(mt,mx+56,mediaSub.isEmpty()?my+32:my+24,15.5f,white,true);
     if(!mediaSub.isEmpty()){
      String ms=mediaSub;p.setTextSize(12);p.setTypeface(Typeface.DEFAULT);
      while(p.measureText(ms)>270)ms=ms.substring(0,ms.length()-1);
      label(ms,mx+56,my+42,12,0xc0dce6f8,false);
     }
     p.setShadowLayer(0,0,0,0);
     for(int b=0;b<3;b++)drawMediaBtn(mx+mw-128+b*46,my+27,b,mediaFocus&&mediaBtn==b);
    }
   }
   float sx=1072,sy=634,sw=136,sh=44,sf=(!mediaFocus&&pos==pins.size())?slide:(!mediaFocus&&previous==pins.size())?1-slide:0;
   if(previous==-1)sf=(!mediaFocus&&pos==pins.size())?1:0;
   c.save();c.translate(sx+sw/2,sy+sh/2);float sscale=1f+.07f*sf;c.scale(sscale,sscale);
   box(-sw/2,-sh/2,sw,sh,22,sf>0?0x33ffffff:0x940e162a);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(sf>0?2.2f:1.2f);
   box(-sw/2,-sh/2,sw,sh,22,sf>0?white:0x38ffffff);
   if(sf>0){p.setStrokeWidth(6);box(-sw/2-3,-sh/2-3,sw+6,sh+6,25,(int)(44*sf)<<24|(accent()&0xffffff));}
   c.save();c.translate(-40,0);p.setColor(sf>0?accent():0xffcfbdff);p.setStrokeWidth(2.2f);
   c.drawCircle(0,0,6.5f,p);
   for(int j=0;j<6;j++){double a=j*Math.PI/3;c.drawLine((float)Math.cos(a)*8,(float)Math.sin(a)*8,(float)Math.cos(a)*10.5f,(float)Math.sin(a)*10.5f,p);}
   c.restore();p.setStyle(Paint.Style.FILL);
   label("Settings",-20,5.5f,16,0xfff2f5fc,sf>0);
   c.restore();
   if(animating)postInvalidateOnAnimation();
   c=null;
   removeCallbacks(tick);if(hasWindowFocus())postDelayed(tick,60000-System.currentTimeMillis()%60000);
  }
  void drawMediaBox(float mx,float my,float mw,float mh,float r,int mb){
   if(mb==1)return;
   if(mb==0){
    box(mx,my+8,mw,mh,r,0x44000814);
    p.setShader(new LinearGradient(mx,my,mx+mw,my+mh,new int[]{0x29ffffff,0x14d2e6ff,0x0dffffff},null,Shader.TileMode.CLAMP));
    box(mx,my,mw,mh,r,0xffffffff);p.setShader(null);
    box(mx,my,mw,mh,r,0x380a1224);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(mediaFocus?2f:1.2f);
    p.setShader(new LinearGradient(mx,my,mx+mw,my+mh,new int[]{mediaFocus?0xd9ffffff:0x75ffffff,0x29ffffff,0x47ffffff},null,Shader.TileMode.CLAMP));
    box(mx,my,mw,mh,r,0xffffffff);p.setShader(null);
   }else{
    int bg=mb==2?0xb310172b:0x52182442;
    box(mx,my+6,mw,mh,r,0x44000612);
    box(mx,my,mw,mh,r,bg);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(mediaFocus?2.2f:1.2f);
    box(mx,my,mw,mh,r,mediaFocus?0xffffffff:0x3dffffff);
   }
   if(mediaFocus){p.setStrokeWidth(6);box(mx-3,my-3,mw+6,mh+6,r+3,0x33000000|(accent()&0xffffff));}
   p.setStyle(Paint.Style.FILL);
  }
  void drawTurntable(float dx,float dy,float dr){
   p.setColor(0x60000000);c.drawCircle(dx,dy+6,dr+2,p);
   c.save();c.translate(dx,dy);c.rotate(discAngle);
   p.setColor(0xff090c14);c.drawCircle(0,0,dr,p);
   if(mediaArt!=null){
    int aw=mediaArt.getWidth(),ah=mediaArt.getHeight();
    int side=(aw*3==ah*4)?Math.min(aw,(int)(ah*0.75f)):Math.min(aw,ah);
    Rect src=new Rect((aw-side)/2,(ah-side)/2,(aw+side)/2,(ah+side)/2);
    c.save();Path clip=new Path();clip.addCircle(0,0,dr-7,Path.Direction.CW);c.clipPath(clip);
    c.drawBitmap(mediaArt,src,new RectF(-(dr-7),-(dr-7),dr-7,dr-7),p);c.restore();
   }else{
    p.setShader(new LinearGradient(-dr,-dr,dr,dr,0xff2b3354,0xff151a2e,Shader.TileMode.CLAMP));
    c.drawCircle(0,0,dr-7,p);p.setShader(null);
    p.setColor(accent());c.drawCircle(-4,10,6.5f,p);c.drawRect(0,-16,4,10,p);c.drawRect(0,-16,14,-11,p);
   }
   p.setStyle(Paint.Style.STROKE);p.setColor(0x33ffffff);p.setStrokeWidth(1.2f);
   c.drawCircle(0,0,dr-2,p);c.drawCircle(0,0,dr-6,p);c.drawCircle(0,0,dr-24,p);
   p.setStyle(Paint.Style.FILL);p.setColor(0xff0e1424);c.drawCircle(0,0,13,p);
   p.setStyle(Paint.Style.STROKE);p.setColor(0xb0ffd281);p.setStrokeWidth(1.4f);c.drawCircle(0,0,13,p);
   p.setStyle(Paint.Style.FILL);p.setColor(0xfff2f6fd);c.drawCircle(0,0,3.8f,p);
   c.restore();
   p.setShader(new LinearGradient(dx-dr,dy-dr,dx+dr,dy+dr,0x36ffffff,0x00ffffff,Shader.TileMode.CLAMP));
   c.drawCircle(dx,dy,dr,p);p.setShader(null);
   float px=dx+dr+15,py=dy-dr+14;
   p.setColor(0xe6232c44);c.drawCircle(px,py,7.5f,p);
   p.setStyle(Paint.Style.STROKE);p.setColor(0x99ffffff);p.setStrokeWidth(1.3f);c.drawCircle(px,py,7.5f,p);
   c.save();c.translate(px,py);c.rotate(mediaPlaying?25f:8f);
   p.setColor(0xffeef4ff);p.setStrokeWidth(2.8f);c.drawLine(0,0,-8,62,p);c.drawLine(-8,62,-19,84,p);
   p.setStyle(Paint.Style.FILL);box(-24,80,8.5f,12.5f,2,accent());
   c.restore();
  }
  void drawMediaBtn(float bx,float by,int b,boolean bf){
   int white=0xffffffff;
   box(bx-19,by-19,38,38,19,bf?0x48ffffff:0x16ffffff);
   if(bf){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);box(bx-19,by-19,38,38,19,accent());p.setStyle(Paint.Style.FILL);}
   int fg=bf?accent():white;p.setColor(fg);
   if(b==0){
    box(bx-8,by-6,2.5f,12,1,fg);
    Path pt=new Path();pt.moveTo(bx-4,by);pt.lineTo(bx+7,by-6);pt.lineTo(bx+7,by+6);pt.close();c.drawPath(pt,p);
   }else if(b==1){
    if(mediaPlaying){box(bx-5,by-6,3.5f,12,1,fg);box(bx+1.5f,by-6,3.5f,12,1,fg);}
    else{Path pt=new Path();pt.moveTo(bx-4,by-7);pt.lineTo(bx+7,by);pt.lineTo(bx-4,by+7);pt.close();c.drawPath(pt,p);}
   }else{
    Path pt=new Path();pt.moveTo(bx-7,by-6);pt.lineTo(bx+4,by);pt.lineTo(bx-7,by+6);pt.close();c.drawPath(pt,p);
    box(bx+5.5f,by-6,2.5f,12,1,fg);
   }
  }
 }
}

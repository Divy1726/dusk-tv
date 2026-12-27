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
 static final String Y="com.amazon.firetv.youtube", C="in.div.tv";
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
 protected void onPause(){active=false;board.removeCallbacks(board.tick);super.onPause();}

 PackageManager pm;
 static long stockUntil;
 void openFireTV(){
  Intent stock=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
     .setPackage("com.amazon.tv.launcher").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
  stockUntil=android.os.SystemClock.elapsedRealtime()+2200;
  try{
   startActivity(stock);
   Toast.makeText(this,"Home  •  Dusk Home",Toast.LENGTH_LONG).show();
  }catch(ActivityNotFoundException | SecurityException ex){
   stockUntil=0;
   Toast.makeText(this,"Amazon Home is unavailable",Toast.LENGTH_SHORT).show();
  }
 }
 public static class Shortcut extends android.accessibilityservice.AccessibilityService {
  private long last;
  private final BroadcastReceiver homePress=new BroadcastReceiver(){
   public void onReceive(Context context,Intent intent){
    if(Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(intent.getAction()) && "homekey".equals(intent.getStringExtra("reason"))){
     stockUntil=0;
     go();
    }
   }
  };
  public void onCreate(){
   super.onCreate();
   registerReceiver(homePress,new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
  }
  public void onDestroy(){
   unregisterReceiver(homePress);
   super.onDestroy();
  }
  private void go(){
   long now=android.os.SystemClock.elapsedRealtime();
   if(now-last<650)return;
   last=now;
   startActivity(new Intent(this,Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
  }
  protected boolean onKeyEvent(KeyEvent e){
   if(e.getKeyCode()!=KeyEvent.KEYCODE_HOME)return false;
   if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)go();
   return true;
  }
  public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event){
   if(android.os.SystemClock.elapsedRealtime()>=stockUntil && "com.amazon.tv.launcher".contentEquals(String.valueOf(event.getPackageName()))&&
      String.valueOf(event.getClassName()).startsWith("com.amazon.tv.launcher.ui.HomeActivity"))go();
  }
  public void onInterrupt(){}
 }
 public static class Boot extends BroadcastReceiver {
  public void onReceive(Context c,Intent i){
   if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())&&c.getSharedPreferences("home",0).getBoolean("boot",true))
    c.startActivity(new Intent(c,Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }
 }
 public void onCreate(android.os.Bundle b){
  super.onCreate(b);pm=getPackageManager();pref=getSharedPreferences("home",0);
  pins.addAll(Arrays.asList(pref.getString("pins",Y+","+C).split(",")));
  if(!pref.getBoolean("dusk_tv_v1",false)){
   int old=pins.indexOf("com.ipvio.stream");
   if(old>=0&&!pins.contains(C))pins.set(old,C);
   else if(!pins.contains(C))pins.add(C);
   pref.edit().putString("pins",android.text.TextUtils.join(",",pins)).putBoolean("dusk_tv_v1",true).apply();
  }
  board=new Board();
  scene=new View(this){
   protected void onDraw(Canvas canvas){
    canvas.scale(getWidth()/1280f,getHeight()/720f);
    board.c=canvas;board.sky(wall());board.c=null;
   }
  };
  FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xff101429);
  scene.setLayerType(View.LAYER_TYPE_HARDWARE,null);root.addView(scene);root.addView(board);setContentView(root);if(wall()==walls.length)readPhoto(false);
 }
 protected void onNewIntent(Intent intent){super.onNewIntent(intent);pos=0;board.invalidate();} protected void onResume(){super.onResume();stockUntil=0;active=true;refresh();board.enter();forecast();}
 String name(String p){
  if(p.equals(Y))return "YouTube";if(p.equals(C))return "Channels";
  String cached=names.get(p);if(cached!=null)return cached;
  try{String s=pm.getApplicationLabel(pm.getApplicationInfo(p,0)).toString();names.put(p,s);return s;}catch(Exception e){return p;}
 }
 Intent launch(String p){Intent i=pm.getLeanbackLaunchIntentForPackage(p);return i==null?pm.getLaunchIntentForPackage(p):i;}
 void open(){
  try{startActivity(launch(pins.get(pos)));}catch(Exception e){Toast.makeText(this,"Install "+name(pins.get(pos))+" first",1).show();}
 }
 void save(){pref.edit().putString("pins",android.text.TextUtils.join(",",pins)).apply();board.invalidate();}
 interface Pick {void at(int i);}
 void sheet(String title,String hint,List<String> rows,Pick pick){
  Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
  int u=Math.max(1,getResources().getDisplayMetrics().heightPixels/180);
  body.setPadding(4*u,4*u,4*u,4*u);
  TextView head=new TextView(this);head.setText(title);head.setTextSize(22);head.setTextColor(accent());
  head.setSingleLine(true);head.setEllipsize(android.text.TextUtils.TruncateAt.END);
  head.setPadding(4*u,2*u,4*u,u);body.addView(head);
  TextView sub=new TextView(this);sub.setText(hint);sub.setTextSize(14);sub.setTextColor(0xffb8c5dc);
  sub.setPadding(4*u,0,4*u,4*u);body.addView(sub);
  ListView list=new ListView(this);list.setDividerHeight(0);
  list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,rows){
   public View getView(int i,View v,ViewGroup g){
    TextView t=(TextView)super.getView(i,v,g);t.setTextColor(0xfff2f5fc);t.setTextSize(16);
    t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setLayoutParams(new AbsListView.LayoutParams(-1,14*u));t.setPadding(4*u,0,3*u,0);return t;
   }
  });
  android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
  bg.setColor((accent()&0xffffff)|0x45000000);bg.setCornerRadius(2*u);list.setSelector(bg);
  body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  list.setOnItemClickListener((v,b,i,l)->{dialog.dismiss();pick.at(i);});
  dialog.setContentView(body);dialog.show();
  Window w=dialog.getWindow();w.setGravity(Gravity.RIGHT);w.setLayout(125*u,-1);w.setDimAmount(.45f);
  w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xf01a1c32));list.requestFocus();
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
  sheet("Settings","Dusk Home",Arrays.asList("Apps   ↑","Edit Home   ↓","Open Amazon Fire TV","Fire TV settings","Dusk TV languages"),i->{
   if(i==0)apps();
   if(i==1)edit();
   if(i==4&&!start(new Intent("in.div.tv.LANGUAGES").setClassName(C,"in.div.tv.TV")))Toast.makeText(this,"Install Dusk TV 2.0",0).show();
   if(i==2)openFireTV();
   if(i==3&&!start(new Intent(android.provider.Settings.ACTION_SETTINGS)))openFireTV();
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
  if(k==21||k==22){
   int next=Math.max(0,Math.min(pins.size(),pos+(k==21?-1:1)));
   if(pos!=next){board.move(next);}return true;
  }
  boolean settings=pos==pins.size();
  if(k==19||k==20||k==82){
   if(e.getRepeatCount()==0&&settings){if(k==19)apps();else if(k==20)edit();else settingsCard();}
   return true;
  }
  if(k==23||k==66){if(e.getRepeatCount()==0){if(settings)settingsCard();else open();}return true;}
  return super.onKeyDown(k,e);
 }
 public void onBackPressed(){pos=0;board.invalidate();}
 final String[] walls={"Alpine glow","Northern lights","Blue hour","Ember dunes","Silk waves","Classic Dusk","Classic teal","Classic midnight"};
 final String[] styles={"Crystal","Rose quartz","Polar blue","Graphite"};
 final int[] accents={0xff97ffe7,0xffffc7df,0xffa7dfff,0xffeeeeff};
 int accent(){return accents[pref.getInt("glass",0)];}
 int wall(){return pref.getInt("wall",pref.getInt("theme",0)==0?0:5+pref.getInt("theme",0));}
 Bitmap custom;
 boolean shown(String k){return pref.getBoolean(k,true);}
 void look(){
  sheet("Personalise","Dusk Home",Arrays.asList("Wallpaper","Glass theme   ·   "+styles[pref.getInt("glass",0)],"Clock, date & weather","Motion   ·   "+(shown("motion")?"On":"Off")),i->{
   if(i==0)wallpapers();
   if(i==1)sheet("Glass theme","Choose a tint",Arrays.asList(styles),j->{pref.edit().putInt("glass",j).apply();board.enter();});
   if(i==2)widgets();
   if(i==3){pref.edit().putBoolean("motion",!shown("motion")).apply();board.enter();}
  });
 }
 void wallpaper(int i){
  pref.edit().putInt("wall",i).apply();scene.invalidate();board.enter();
 }
 void wallpapers(){
  ArrayList<String> choices=new ArrayList<>(Arrays.asList(walls));
  choices.add("My photo");int active=wall();choices.set(active,choices.get(active)+"    ✓");
  sheet("Wallpaper","Choose a scene",choices,i->{
   if(i==walls.length)readPhoto(true);
   else {custom=null;wallpaper(i);}
  });
 }
 void readPhoto(boolean select){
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
    custom=b;wallpaper(walls.length);
   });
  }).start();
 }
 String city(){return pref.getString("city","Ahmedabad");}
 String coords(){return pref.getString("coords","23.0225,72.5714");}
 void widgets(){
  String[] keys={"clock","date","weather"};
  ArrayList<String> rows=new ArrayList<>();for(String k:keys)rows.add(Character.toUpperCase(k.charAt(0))+k.substring(1)+"    "+(shown(k)?"On":"Off"));
  rows.add("City   ·   "+city());rows.add("Refresh weather");
  sheet("Widgets","Weather by Open-Meteo",rows,i->{
   if(i<3){pref.edit().putBoolean(keys[i],!shown(keys[i])).apply();board.invalidate();if(i==2)forecast();widgets();}
   if(i==3)searchCity();
   if(i==4){pref.edit().putBoolean("weather",true).apply();retry=0;pref.edit().remove("updated").apply();forecast();board.invalidate();}
  });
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
     for(int x=0;x<520;x+=7){
      float h=(float)(Math.pow(1-x/520.,1.7)*(120+r.nextInt(118)))+6;
      float y=440+x*.18f;box(x,y-h*.26f,8,300,0,0xff0b1228);
      for(int k=0;k<6;k++){
       float a=y-h+k*h*.13f,b=h*(.047f+.017f*k);
       Path pine=new Path();pine.moveTo(x,a);pine.lineTo(x-b,a+h*.29f);pine.lineTo(x,a+h*.23f);pine.lineTo(x+b,a+h*.29f);pine.close();c.drawPath(pine,p);
      }
     }c.restore();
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
   label(line,1200-p.measureText(line),155,21,0xfff1eefb,false);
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
   int first=Math.max(0,Math.min(pos-1,pins.size()-3)),n=Math.min(4,pins.size()+1);
   for(int i=0;i<n;i++){
    int index=i+first;String id=index==pins.size()?"":pins.get(index);boolean focus=index==pos;
    float intro=ease(began,310+i*65);
    float f=focus?slide:index==previous?1-slide:0;
    if(previous==-1)f=focus?1:0;
    animating|=intro<1;
    float x=640+(i-(n-1)*.5f)*286,y=536-11*f+48*(1-intro);
    c.save();float scale=.91f+.09f*intro+.045f*f;c.scale(scale,scale,x,y);
    int tone=new int[]{0x56243358,0x6d692745,0x74214785,0xc3151520}[pref.getInt("glass",0)];
    box(x-128,y-72,256,152,23,0x3000081d);
    box(x-128,y-76,256,152,23,tone);
    p.setShader(new LinearGradient(x-105,y-76,x+104,y+93,(int)(60+f*34)<<24|0xffffff,0x08ffffff,Shader.TileMode.CLAMP));
    box(x-128,y-76,256,152,23,white);p.setShader(null);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.6f);
    box(x-128,y-76,256,152,23,0x68ffffff);
    if(f>0){
     p.setStrokeWidth(3.5f);box(x-132,y-80,264,160,27,(int)(255*f)<<24|0xffffff);
     p.setStrokeWidth(9);box(x-136,y-84,272,168,31,(int)(36*f)<<24|(accent()&0xffffff));
    }
    p.setStyle(Paint.Style.FILL);
    if(id.equals(Home.Y)){
     box(x-82,y-18,52,36,10,0xfffa0032);Path tri=new Path();tri.moveTo(x-61,y-9);tri.lineTo(x-46,y);tri.lineTo(x-61,y+9);tri.close();p.setColor(white);c.drawPath(tri,p);
     label("YouTube",x-23,y+10,27,white,true);
    }else if(id.isEmpty()){
     c.save();c.translate(x-66,y);c.rotate(-45);
     box(-13,-7,26,14,1.5f,0xffcfbdff);
     box(16,-7,7,14,2,0xffcfbdff);
     Path nib=new Path();nib.moveTo(-16,-7);nib.lineTo(-16,7);nib.lineTo(-26,0);nib.close();
     p.setColor(0xffcfbdff);c.drawPath(nib,p);c.restore();
     label("Settings",x-31,y+9,26,white,true);
    }else if(id.equals(C)){
     p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);box(x-85,y-15,39,27,5,accent());p.setStyle(Paint.Style.FILL);box(x-78,y+18,25,3,2,accent());
     label("Channels",x-29,y+9,26,white,true);
    }else{
     try{android.graphics.drawable.Drawable icon=icons.get(id);if(icon==null){icon=pm.getApplicationIcon(id);icons.put(id,icon);}icon.setBounds((int)x-29,(int)y-48,(int)x+29,(int)y+10);icon.draw(c);}catch(Exception ignored){}
     p.setTextSize(21);String l=name(id);while(p.measureText(l)>205)l=l.substring(0,l.length()-1);label(l,x-p.measureText(l)/2,y+44,21,white,true);
    }
    c.restore();
   }
   if(animating)postInvalidateOnAnimation();
   c=null;
   removeCallbacks(tick);if(hasWindowFocus())postDelayed(tick,60000-System.currentTimeMillis()%60000);
  }
 }
}

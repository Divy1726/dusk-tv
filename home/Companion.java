package in.div.home;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/**
 * Tiny LAN-only Phone Companion HTTP server for Dusk Home.
 * - Started on demand from Settings -> Phone companion
 * - Auto-stops after 10 minutes of inactivity to save RAM
 * - One-time 4-digit PIN pairing + random session token
 * - Zero external dependencies, zero CDN, single offline HTML page
 */
final class Companion {
 static final int PORT=8787;
 static final long IDLE_MS=10*60*1000L;
 static final long MAX_APK=120L*1024*1024;
 static final long MAX_IMG=15L*1024*1024;

 private static ServerSocket server;
 private static Thread loop;
 private static volatile boolean running;
 private static volatile long lastHit;
 private static volatile String pin="",token="",lanIp="";
 private static final Handler H=new Handler(Looper.getMainLooper());
 private static Home homeRef;
 private static final Runnable idleCheck=new Runnable(){
  public void run(){
   if(!running)return;
   if(System.currentTimeMillis()-lastHit>IDLE_MS){stop();return;}
   H.postDelayed(this,30000L);
  }
 };

 static boolean isRunning(){return running;}
 static String url(){return lanIp.isEmpty()?"":"http://"+lanIp+":"+PORT;}
 static String getPin(){return pin;}

 static String findLanIp(){
  try{
   Enumeration<NetworkInterface> nis=NetworkInterface.getNetworkInterfaces();
   while(nis.hasMoreElements()){
    NetworkInterface ni=nis.nextElement();
    if(!ni.isUp()||ni.isLoopback())continue;
    Enumeration<InetAddress> addrs=ni.getInetAddresses();
    while(addrs.hasMoreElements()){
     InetAddress a=addrs.nextElement();
     if(a instanceof Inet4Address&&a.isSiteLocalAddress())return a.getHostAddress();
    }
   }
  }catch(Exception ignored){}
  return "";
 }

 static synchronized boolean start(Home h){
  homeRef=h;
  if(running)return true;
  lanIp=findLanIp();
  if(lanIp.isEmpty())return false;
  SecureRandom sr=new SecureRandom();
  pin=String.format(Locale.ROOT,"%04d",sr.nextInt(10000));
  token=Long.toHexString(sr.nextLong())+Long.toHexString(sr.nextLong());
  try{
   server=new ServerSocket(PORT,8,InetAddress.getByName(lanIp));
  }catch(Exception e){
   try{server=new ServerSocket(PORT,8);}catch(Exception ex){return false;}
  }
  running=true;lastHit=System.currentTimeMillis();
  H.removeCallbacks(idleCheck);H.postDelayed(idleCheck,30000L);
  loop=new Thread(()->{
   while(running){
    try{
     final Socket s=server.accept();
     s.setSoTimeout(15000);
     new Thread(()->handle(s)).start();
    }catch(Exception e){if(!running)break;}
   }
  },"dusk-companion");
  loop.setDaemon(true);loop.start();
  return true;
 }

 static synchronized void stop(){
  running=false;H.removeCallbacks(idleCheck);
  try{if(server!=null)server.close();}catch(Exception ignored){}
  server=null;token="";pin="";
  if(homeRef!=null){
   File dir=homeRef.getExternalFilesDir("received");
   if(dir!=null&&dir.isDirectory()){
    File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();
   }
  }
 }

 static void showDialog(Home h){
  if(!start(h)){
   Toast.makeText(h,"Connect Wi-Fi first",Toast.LENGTH_SHORT).show();
   return;
  }
  String u=url();
  LinearLayout box=new LinearLayout(h);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER_HORIZONTAL);box.setPadding(32,26,32,20);
  ImageView qrView=new ImageView(h);
  Bitmap qr=Qr.encode(u,280);
  qrView.setImageBitmap(qr);
  LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(240,240);qp.bottomMargin=16;
  box.addView(qrView,qp);

  TextView t1=new TextView(h);t1.setText(u);t1.setTextColor(0xff76ecd1);t1.setTextSize(18f);t1.setGravity(Gravity.CENTER);
  TextView t2=new TextView(h);t2.setText("Pairing PIN:  "+pin);t2.setTextColor(Color.WHITE);t2.setTextSize(22f);t2.setTypeface(Typeface.create("sans-serif-medium",0));t2.setGravity(Gravity.CENTER);t2.setPadding(0,8,0,6);
  TextView t3=new TextView(h);t3.setText("Scan QR with phone browser · Auto-stops in 10m\nLAN only · No app install needed");t3.setTextColor(0xffa9b8d4);t3.setTextSize(12.5f);t3.setGravity(Gravity.CENTER);
  box.addView(t1);box.addView(t2);box.addView(t3);

  AlertDialog d=new AlertDialog.Builder(h).setTitle("Phone Companion").setView(box)
   .setPositiveButton("Keep running",(x,i)->{})
   .setNegativeButton("Stop server",(x,i)->stop()).create();
  if(d.getWindow()!=null)d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff101628));
  d.show();
 }

 private static void handle(Socket s){
  try(InputStream in=new BufferedInputStream(s.getInputStream());OutputStream out=s.getOutputStream()){
   lastHit=System.currentTimeMillis();
   String reqLine=readLine(in);
   if(reqLine==null||reqLine.isEmpty())return;
   String[] parts=reqLine.split(" ");
   if(parts.length<2)return;
   String method=parts[0],target=parts[1];
   String path=target,query="";
   int qi=target.indexOf('?');if(qi>=0){path=target.substring(0,qi);query=target.substring(qi+1);}
   HashMap<String,String> hdr=new HashMap<>();
   String hl;
   while((hl=readLine(in))!=null&&!hl.isEmpty()){
    int c=hl.indexOf(':');if(c>0)hdr.put(hl.substring(0,c).trim().toLowerCase(Locale.ROOT),hl.substring(c+1).trim());
   }
   long len=0;try{len=Long.parseLong(hdr.getOrDefault("content-length","0"));}catch(Exception ignored){}

   if(method.equals("GET")&&(path.equals("/")||path.equals("/index.html"))){
    send(out,200,"text/html; charset=utf-8",HTML.getBytes(StandardCharsets.UTF_8));
    return;
   }
   if(method.equals("POST")&&path.equals("/pair")){
    String p=param(query,"pin");
    if(pin.equals(p)&&!pin.isEmpty()){
     send(out,200,"application/json",("{\"ok\":true,\"token\":\""+token+"\"}").getBytes(StandardCharsets.UTF_8));
    }else{
     send(out,401,"application/json","{\"ok\":false,\"error\":\"Wrong PIN\"}".getBytes(StandardCharsets.UTF_8));
    }
    return;
   }
   // Auth check for all other endpoints
   String auth=hdr.getOrDefault("x-token","");
   if(token.isEmpty()||!token.equals(auth)){
    send(out,401,"application/json","{\"ok\":false,\"error\":\"Unauthorized\"}".getBytes(StandardCharsets.UTF_8));
    return;
   }
   if(method.equals("POST")&&path.equals("/key")){
    String k=param(query,"k");
    H.post(()->dispatchKey(k));
    send(out,200,"application/json","{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
    return;
   }
   if(method.equals("POST")&&path.equals("/text")){
    String txt=readBodyString(in,(int)Math.min(len,4096));
    H.post(()->injectText(txt));
    send(out,200,"application/json","{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
    return;
   }
   if(method.equals("POST")&&path.equals("/link")){
    String u=readBodyString(in,(int)Math.min(len,2048)).trim();
    H.post(()->openLink(u));
    send(out,200,"application/json","{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
    return;
   }
   if(method.equals("GET")&&path.equals("/pins")){
    Home h=homeRef;
    StringBuilder sb=new StringBuilder("[");
    if(h!=null)for(int i=0;i<h.pins.size();i++){
     String id=h.pins.get(i);
     if(i>0)sb.append(',');
     sb.append("{\"id\":\"").append(esc(id)).append("\",\"name\":\"").append(esc(h.name(id))).append("\"}");
    }
    sb.append(']');
    send(out,200,"application/json",sb.toString().getBytes(StandardCharsets.UTF_8));
    return;
   }
   if(method.equals("POST")&&path.equals("/pins/move")){
    int idx=Integer.parseInt(param(query,"i"));
    int dir=Integer.parseInt(param(query,"d"));
    H.post(()->{
     Home h=homeRef;if(h==null)return;
     int to=idx+dir;
     if(idx>=0&&idx<h.pins.size()&&to>=0&&to<h.pins.size()){
      Collections.swap(h.pins,idx,to);h.save();
     }
    });
    send(out,200,"application/json","{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
    return;
   }
   if(method.equals("POST")&&path.equals("/upload")){
    String name=param(query,"name").replaceAll("[^a-zA-Z0-9._-]","_");
    boolean isApk=name.toLowerCase(Locale.ROOT).endsWith(".apk");
    long cap=isApk?MAX_APK:MAX_IMG;
    if(len<=0||len>cap){send(out,413,"application/json","{\"ok\":false,\"error\":\"File too large\"}".getBytes(StandardCharsets.UTF_8));return;}
    Home h=homeRef;if(h==null){send(out,500,"application/json","{\"ok\":false}".getBytes(StandardCharsets.UTF_8));return;}
    File dir=h.getExternalFilesDir(isApk?"received":null);
    if(dir==null){send(out,500,"application/json","{\"ok\":false}".getBytes(StandardCharsets.UTF_8));return;}
    if(!dir.exists())dir.mkdirs();
    File outF=new File(dir,isApk?name:"wallpaper.jpg");
    try(FileOutputStream fos=new FileOutputStream(outF)){
     byte[] buf=new byte[8192];long left=len;
     while(left>0){int r=in.read(buf,0,(int)Math.min(buf.length,left));if(r<0)break;fos.write(buf,0,r);left-=r;}
    }
    if(isApk){
     H.post(()->{
      try{
       Intent in2=new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.fromFile(outF),"application/vnd.android.package-archive").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
       h.startActivity(in2);
      }catch(Exception ex){Toast.makeText(h,"Saved APK in received/",Toast.LENGTH_LONG).show();}
     });
    }else{
     H.post(()->h.readPhoto(true,()->Toast.makeText(h,"Wallpaper updated",Toast.LENGTH_SHORT).show()));
    }
    send(out,200,"application/json","{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
    return;
   }
   send(out,404,"text/plain","Not found".getBytes(StandardCharsets.UTF_8));
  }catch(Exception ignored){}
 }

 private static void dispatchKey(String k){
  Home h=homeRef;if(h==null)return;
  if("vol+".equals(k)||"vol-".equals(k)||"mute".equals(k)){
   AudioManager am=(AudioManager)h.getSystemService(Context.AUDIO_SERVICE);
   if(am!=null){
    if("vol+".equals(k))am.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_RAISE,AudioManager.FLAG_SHOW_UI);
    else if("vol-".equals(k))am.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);
    else am.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_TOGGLE_MUTE,AudioManager.FLAG_SHOW_UI);
   }
   return;
  }
  if("pp".equals(k)){h.mediaSend(1);return;}
  if("home".equals(k)){InstantHome.launchFast(h);return;}
  if("back".equals(k)&&Home.Shortcut.inst!=null){Home.Shortcut.inst.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);return;}
  int kc="up".equals(k)?19:"down".equals(k)?20:"left".equals(k)?21:"right".equals(k)?22:"ok".equals(k)?23:"menu".equals(k)?82:"back".equals(k)?4:0;
  if(kc>0&&Home.activeHome!=null){
   KeyEvent ev=new KeyEvent(KeyEvent.ACTION_DOWN,kc);
   Home.activeHome.onKeyDown(kc,ev);
  }
 }

 private static void injectText(String text){
  if(Home.Shortcut.inst==null)return;
  AccessibilityNodeInfo root=Home.Shortcut.inst.getRootInActiveWindow();
  if(root==null)return;
  AccessibilityNodeInfo f=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
  if(f!=null){
   Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);
   f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
  }
 }

 private static void openLink(String u){
  Home h=homeRef;if(h==null||!(u.startsWith("http://")||u.startsWith("https://")))return;
  Intent in=new Intent(Intent.ACTION_VIEW,Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  if(u.contains("youtube.com")||u.contains("youtu.be"))in.setPackage(Home.Y);
  if(!h.start(in)){
   in.setPackage(null);
   if(!h.start(in))Toast.makeText(h,"No app found to open link",Toast.LENGTH_SHORT).show();
  }
 }

 private static String readLine(InputStream in)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();int c;
  while((c=in.read())!=-1){if(c=='\n')break;if(c!='\r')b.write(c);}
  return (c==-1&&b.size()==0)?null:b.toString("UTF-8");
 }
 private static String readBodyString(InputStream in,int len)throws IOException{
  byte[] b=new byte[len];int off=0;
  while(off<len){int r=in.read(b,off,len-off);if(r<0)break;off+=r;}
  return new String(b,0,off,StandardCharsets.UTF_8);
 }
 private static String param(String q,String key){
  for(String p:q.split("&")){int i=p.indexOf('=');if(i>0&&p.substring(0,i).equals(key))try{return URLDecoder.decode(p.substring(i+1),"UTF-8");}catch(Exception e){return p.substring(i+1);}}
  return "";
 }
 private static String esc(String s){return s.replace("\\","\\\\").replace("\"","\\\"");}
 private static void send(OutputStream out,int code,String type,byte[] body)throws IOException{
  String hdr="HTTP/1.1 "+code+" OK\r\nContent-Type: "+type+"\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n";
  out.write(hdr.getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
 }

 static final String HTML="<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1,user-scalable=no'><title>Dusk Remote</title>"+
  "<style>*{box-sizing:border-box}body{margin:0;padding:16px;background:#0a0f1c;color:#f1f5f9;font:15px/1.4 -apple-system,system-ui,sans-serif;max-width:420px;margin:auto}"+
  ".card{background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.12);border-radius:18px;padding:14px;margin-bottom:12px}"+
  "h2{margin:0 0 10px;font-size:16px;color:#76ecd1}input,button{font:inherit;border-radius:12px;border:1px solid rgba(255,255,255,.14);background:rgba(255,255,255,.08);color:#fff;padding:11px}"+
  "input{width:100%}button{cursor:pointer}button:active{background:#76ecd1;color:#08101c}"+
  ".pad{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.ok{background:#76ecd1;color:#08101c;font-weight:700}.row{display:flex;gap:8px;margin-top:8px}.row>*{flex:1}"+
  ".hide{display:none}.muted{font-size:12px;color:#94a3b8;margin-top:6px}</style></head><body>"+
  "<div id=pair class=card><h2>Pair with Dusk Home</h2><input id=pin placeholder='4-digit PIN' inputmode=numeric maxlength=4><button style='width:100%;margin-top:8px' class=ok onclick=doPair()>Connect</button><div id=err class=muted></div></div>"+
  "<div id=app class=hide>"+
  "<div class=card><h2>Remote</h2><div class=pad><div></div><button onclick=k('up')>▲</button><div></div><button onclick=k('left')>◀</button><button class=ok onclick=k('ok')>OK</button><button onclick=k('right')>▶</button><div></div><button onclick=k('down')>▼</button><div></div></div>"+
  "<div class=row><button onclick=k('back')>Back</button><button onclick=k('home')>Home</button><button onclick=k('menu')>Menu</button></div>"+
  "<div class=row><button onclick=k('vol-')>Vol −</button><button onclick=k('mute')>Mute</button><button onclick=k('vol+')>Vol +</button><button onclick=k('pp')>⏯</button></div></div>"+
  "<div class=card><h2>Keyboard & Link</h2><div class=row><input id=txt placeholder='Type to TV search box'><button style='flex:0 0 80px' onclick=sendTxt()>Send</button></div>"+
  "<div class=row><input id=lnk placeholder='Paste URL / YouTube link'><button style='flex:0 0 80px' onclick=sendLink()>Open</button></div></div>"+
  "<div class=card><h2>Send Photo / APK</h2><input id=file type=file accept='image/*,.apk'><button style='width:100%;margin-top:8px' onclick=sendFile()>Upload to TV</button><div id=fstat class=muted>Photo sets wallpaper · APK opens install prompt</div></div>"+
  "<div class=card><h2>Reorder Home Tiles</h2><div id=pins></div><div class=muted>Changes reflect on Dusk Home live. Queue-over-intent for Dusk TV/Music not exposed yet.</div></div>"+
  "</div><script>let T='';async function api(p,o={}){o.headers=Object.assign({'X-Token':T},o.headers||{});return fetch(p,o)}"+
  "async function doPair(){let r=await fetch('/pair?pin='+encodeURIComponent(pin.value),{method:'POST'}),j=await r.json();if(j.ok){T=j.token;pair.className='hide';app.className='';loadPins()}else err.textContent='Wrong PIN'}"+
  "function k(x){api('/key?k='+x,{method:'POST'})}"+
  "function sendTxt(){api('/text',{method:'POST',body:txt.value});txt.value=''}"+
  "function sendLink(){api('/link',{method:'POST',body:lnk.value});lnk.value=''}"+
  "async function sendFile(){let f=file.files[0];if(!f)return;fstat.textContent='Uploading...';let r=await api('/upload?name='+encodeURIComponent(f.name),{method:'POST',body:f});fstat.textContent=r.ok?'Sent!':'Failed ('+r.status+')'}"+
  "async function loadPins(){let r=await api('/pins'),a=await r.json();pins.innerHTML=a.map((p,i)=>`<div class=row style='align-items:center'><span style='flex:2'>${p.name}</span><button onclick=mv(${i},-1)>↑</button><button onclick=mv(${i},1)>↓</button></div>`).join('')}"+
  "async function mv(i,d){await api('/pins/move?i='+i+'&d='+d,{method:'POST'});loadPins()}</script></body></html>";
}

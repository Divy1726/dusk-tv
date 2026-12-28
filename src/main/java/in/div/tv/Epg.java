package in.div.tv;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import org.xmlpull.v1.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;
import java.util.zip.*;

/**
 * Optional, stream-parsed XMLTV EPG + programme reminders for Dusk TV.
 * - Off by default; never blocks playback or loads full XML into memory.
 * - Uses GaneshT2305/india-epg (verified ~892 KB gz, ~71% match on our 323-ch playlist).
 * - Reminders persist across reboot via lightweight AlarmManager.set + BroadcastReceiver.
 */
final class Epg {
 static final String URL_IN="https://GaneshT2305.github.io/india-epg/epg.xml.gz";
 static final String PREF="dusk_epg";
 static final String ACTION_REMIND="in.div.tv.EPG_REMIND";
 static final long MAX_CACHE_BYTES=4L*1024*1024;
 static final long WINDOW_MS=24L*3600*1000;

 static class Prog {
  final String title;
  final long start,stop;
  Prog(String t,long s,long e){title=t;start=s;stop=e;}
 }
 static class Reminder {
  final String chId,chName,title;
  final long start;
  final boolean autoSwitch;
  Reminder(String id,String cn,String t,long st,boolean a){chId=id;chName=cn;title=t;start=st;autoSwitch=a;}
 }

 static volatile boolean busy;
 static volatile String lastStatus="Off";
 static final HashMap<String,ArrayList<Prog>> data=new HashMap<>();

 static SharedPreferences sp(Context c){return c.getSharedPreferences(PREF,0);}
 static boolean enabled(Context c){return sp(c).getBoolean("enabled",false);}
 static void setEnabled(Context c,boolean on){
  sp(c).edit().putBoolean("enabled",on).apply();
  if(!on){data.clear();lastStatus="Off";}
  else lastStatus=data.isEmpty()?"Ready to refresh":lastStatus;
 }
 static File cacheFile(Context c){return new File(c.getFilesDir(),"epg_cache.txt");}
 static String cacheSize(Context c){
  File f=cacheFile(c);if(!f.exists())return "0 KB";
  long kb=Math.max(1,f.length()/1024);return kb<1024?kb+" KB":String.format(Locale.ROOT,"%.1f MB",kb/1024f);
 }
 static String lastUpdated(Context c){
  long t=sp(c).getLong("updated",0);if(t<=0)return "Never";
  return new SimpleDateFormat("d MMM HH:mm",Locale.ROOT).format(new Date(t));
 }

 static String norm(String s){
  if(s==null)return "";
  return s.toLowerCase(Locale.ROOT).replaceAll("@.*$","").replace(".in","").replaceAll("[^a-z0-9]","").replace("hd","").replace("sd","");
 }

 static Prog[] nowNext(String chId){
  if(chId==null)return null;
  ArrayList<Prog> list=data.get(chId);
  if(list==null||list.isEmpty())return null;
  long now=System.currentTimeMillis();
  Prog cur=null,nxt=null;
  for(Prog p:list){
   if(p.start<=now&&p.stop>now){cur=p;}
   else if(p.start>now&&nxt==null){nxt=p;if(cur!=null)break;}
  }
  if(cur==null&&nxt==null)return null;
  return new Prog[]{cur,nxt};
 }

 static ArrayList<Prog> upcoming(String chId,int max){
  ArrayList<Prog> out=new ArrayList<>();
  ArrayList<Prog> list=data.get(chId);if(list==null)return out;
  long now=System.currentTimeMillis();
  for(Prog p:list){if(p.stop>now){out.add(p);if(out.size()>=max)break;}}
  return out;
 }

 static void loadCache(Context c){
  if(!enabled(c))return;
  File f=cacheFile(c);if(!f.exists())return;
  data.clear();
  try(BufferedReader br=new BufferedReader(new FileReader(f))){
   String line;
   while((line=br.readLine())!=null){
    String[] parts=line.split("\t",4);if(parts.length<4)continue;
    String id=parts[0];long st=Long.parseLong(parts[1]),en=Long.parseLong(parts[2]);String t=parts[3];
    data.computeIfAbsent(id,k->new ArrayList<>()).add(new Prog(t,st,en));
   }
   lastStatus=data.size()+" channels cached";
  }catch(Exception e){lastStatus="Cache read error";}
 }

 static void clearCache(Context c){
  data.clear();cacheFile(c).delete();
  sp(c).edit().remove("updated").apply();
  lastStatus=enabled(c)?"Cleared":"Off";
 }

 static void maybeAutoRefresh(Context c,List<TV.Station> stations,Runnable done){
  if(!enabled(c))return;
  long age=System.currentTimeMillis()-sp(c).getLong("updated",0);
  if(age>24L*3600*1000)refresh(c,stations,done);
  else if(data.isEmpty()){loadCache(c);if(done!=null)done.run();}
 }

 static void refresh(Context c,List<TV.Station> stations,Runnable done){
  if(busy)return;busy=true;lastStatus="Updating…";
  final HashMap<String,String> idMap=new HashMap<>();
  final HashMap<String,String> normMap=new HashMap<>();
  for(TV.Station s:stations){
   idMap.put(s.id,s.id);
   normMap.put(norm(s.id),s.id);
   normMap.put(norm(s.name),s.id);
  }
  new Thread(()->{
   HttpURLConnection conn=null;
   HashMap<String,ArrayList<Prog>> nextData=new HashMap<>();
   HashMap<String,String> epgToOur=new HashMap<>();
   long now=System.currentTimeMillis(),horizon=now+WINDOW_MS;
   try{
    conn=(HttpURLConnection)new URL(URL_IN).openConnection();
    conn.setConnectTimeout(8000);conn.setReadTimeout(20000);
    conn.setRequestProperty("User-Agent","DuskTV/2.1");
    try(InputStream in=new GZIPInputStream(new BufferedInputStream(conn.getInputStream()))){
     XmlPullParser xp=XmlPullParserFactory.newInstance().newPullParser();
     xp.setInput(in,"UTF-8");
     int ev=xp.getEventType();
     String curChId=null,curProgCh=null,curTitle="";long curSt=0,curEn=0;
     boolean inDisp=false,inTitle=false;
     while(ev!=XmlPullParser.END_DOCUMENT){
      if(ev==XmlPullParser.START_TAG){
       String tag=xp.getName();
       if("channel".equals(tag)){
        curChId=xp.getAttributeValue(null,"id");
        if(curChId!=null&&idMap.containsKey(curChId))epgToOur.put(curChId,curChId);
        else if(curChId!=null){
         String hit=normMap.get(norm(curChId));if(hit!=null)epgToOur.put(curChId,hit);
        }
       }else if("display-name".equals(tag)&&curChId!=null&&!epgToOur.containsKey(curChId)){
        inDisp=true;
       }else if("programme".equals(tag)){
        String rawCh=xp.getAttributeValue(null,"channel");
        curProgCh=rawCh!=null?epgToOur.get(rawCh):null;
        if(curProgCh!=null){
         curSt=parseXmlTime(xp.getAttributeValue(null,"start"));
         curEn=parseXmlTime(xp.getAttributeValue(null,"stop"));
         curTitle="";
         if(curEn<=now||curSt>horizon)curProgCh=null;
        }
       }else if("title".equals(tag)&&curProgCh!=null){
        inTitle=true;
       }
      }else if(ev==XmlPullParser.TEXT){
       if(inDisp&&curChId!=null){
        String hit=normMap.get(norm(xp.getText()));if(hit!=null)epgToOur.put(curChId,hit);
       }else if(inTitle&&curProgCh!=null){
        curTitle=xp.getText().replace('\t',' ').replace('\n',' ').trim();
       }
      }else if(ev==XmlPullParser.END_TAG){
       String tag=xp.getName();
       if("display-name".equals(tag))inDisp=false;
       else if("title".equals(tag))inTitle=false;
       else if("channel".equals(tag))curChId=null;
       else if("programme".equals(tag)&&curProgCh!=null){
        if(!curTitle.isEmpty()){
         ArrayList<Prog> list=nextData.computeIfAbsent(curProgCh,k->new ArrayList<>());
         if(list.size()<40)list.add(new Prog(curTitle,curSt,curEn));
        }
        curProgCh=null;
       }
      }
      ev=xp.next();
     }
    }
    // Persist bounded cache
    File cf=cacheFile(c);
    long written=0;
    try(BufferedWriter bw=new BufferedWriter(new FileWriter(cf))){
     for(Map.Entry<String,ArrayList<Prog>> e:nextData.entrySet()){
      for(Prog p:e.getValue()){
       String row=e.getKey()+"\t"+p.start+"\t"+p.stop+"\t"+p.title+"\n";
       written+=row.length();if(written>MAX_CACHE_BYTES)break;
       bw.write(row);
      }
      if(written>MAX_CACHE_BYTES)break;
     }
    }
    data.clear();data.putAll(nextData);
    sp(c).edit().putLong("updated",System.currentTimeMillis()).apply();
    lastStatus=data.size()+" channels matched";
   }catch(Exception ex){
    lastStatus="EPG unavailable";
   }finally{
    if(conn!=null)conn.disconnect();
    busy=false;
    if(done!=null)new Handler(Looper.getMainLooper()).post(done);
   }
  },"dusk-epg").start();
 }

 private static long parseXmlTime(String s){
  if(s==null||s.length()<14)return 0;
  try{
   String core=s.substring(0,14);
   String tz=s.length()>=20?s.substring(15,20):"+0000";
   SimpleDateFormat f=new SimpleDateFormat("yyyyMMddHHmmss Z",Locale.ROOT);
   Date d=f.parse(core+" "+tz);
   return d!=null?d.getTime():0;
  }catch(Exception e){return 0;}
 }

 // --- Reminders ---
 static ArrayList<Reminder> loadReminders(Context c){
  ArrayList<Reminder> out=new ArrayList<>();
  long now=System.currentTimeMillis()-60000;
  String raw=sp(c).getString("reminders","");
  if(raw.isEmpty())return out;
  for(String line:raw.split("\n")){
   String[] p=line.split("\t",5);if(p.length<5)continue;
   try{long st=Long.parseLong(p[3]);if(st>now)out.add(new Reminder(p[0],p[1],p[2],st,"1".equals(p[4])));}catch(Exception ignored){}
  }
  return out;
 }
 static void saveReminders(Context c,List<Reminder> list){
  StringBuilder sb=new StringBuilder();
  for(Reminder r:list)sb.append(r.chId).append('\t').append(r.chName).append('\t').append(r.title).append('\t').append(r.start).append('\t').append(r.autoSwitch?'1':'0').append('\n');
  sp(c).edit().putString("reminders",sb.toString()).apply();
 }
 static void addReminder(Context c,Reminder r){
  ArrayList<Reminder> list=loadReminders(c);
  list.removeIf(x->x.chId.equals(r.chId)&&x.start==r.start);
  list.add(r);saveReminders(c,list);schedule(c,r);
 }
 static void schedule(Context c,Reminder r){
  AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(am==null)return;
  Intent in=new Intent(c,ReminderReceiver.class).setAction(ACTION_REMIND)
   .putExtra("id",r.chId).putExtra("ch",r.chName).putExtra("t",r.title).putExtra("auto",r.autoSwitch);
  int req=(r.chId+r.start).hashCode();
  PendingIntent pi=PendingIntent.getBroadcast(c,req,in,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  am.set(AlarmManager.RTC_WAKEUP,Math.max(System.currentTimeMillis()+1000,r.start),pi);
 }
 static void rescheduleAll(Context c){
  for(Reminder r:loadReminders(c))schedule(c,r);
 }

 public static class ReminderReceiver extends BroadcastReceiver {
  public void onReceive(Context c,Intent i){
   if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())){rescheduleAll(c);return;}
   if(!ACTION_REMIND.equals(i.getAction()))return;
   String id=i.getStringExtra("id"),ch=i.getStringExtra("ch"),t=i.getStringExtra("t");
   boolean auto=i.getBooleanExtra("auto",false);
   Intent launch=new Intent(c,TV.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP)
    .putExtra("remind_id",id).putExtra("remind_ch",ch).putExtra("remind_t",t).putExtra("remind_auto",auto);
   try{c.startActivity(launch);}catch(Exception ignored){Toast.makeText(c,"Starting: "+t+" on "+ch,Toast.LENGTH_LONG).show();}
  }
 }
}

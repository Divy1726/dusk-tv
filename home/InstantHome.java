package in.div.home;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Instant Home helper for Dusk Home (no root).
 * Combines:
 *  - PendingIntent Alarm launch (dumbtv Guard pattern) to bypass Android 9's 5s post-HOME delay
 *  - TYPE_ACCESSIBILITY_OVERLAY Dusk cover (FireFrame pattern) to hide Amazon Launcher flash
 *  - Crash guard (3 crashes in 5 min -> auto-pause 1 hour so user is never stuck)
 *  - 10s Back-hold emergency undo inside AccessibilityService
 */
final class InstantHome {
 static final String PREF="instant_home";
 static final long CRASH_WINDOW_MS=5*60*1000L;
 static final long PAUSE_MS=60*60*1000L;
 static final long OVERLAY_MAX_MS=1800L;
 static final long BACK_UNDO_MS=10000L;

 private static View cover;
 private static WindowManager coverWm;
 private static final Handler H=new Handler(Looper.getMainLooper());
 private static final Runnable hideTask=InstantHome::hideCover;

 static SharedPreferences sp(Context c){return c.getSharedPreferences(PREF,0);}
 static boolean enabled(Context c){return sp(c).getBoolean("enabled",false);}
 static boolean adbOn(Context c){
  try{return Settings.Global.getInt(c.getContentResolver(),Settings.Global.ADB_ENABLED,0)==1;}
  catch(Exception e){return false;}
 }
 static boolean isPaused(Context c){
  long until=sp(c).getLong("paused_until",0);
  if(until>0&&System.currentTimeMillis()>=until){sp(c).edit().remove("paused_until").remove("crashes").apply();return false;}
  return until>System.currentTimeMillis();
 }
 static String status(Context c){
  if(isPaused(c)){
   long m=Math.max(1,(sp(c).getLong("paused_until",0)-System.currentTimeMillis())/60000L);
   return "Paused (crash guard · "+m+"m left)";
  }
  if(!enabled(c))return "Off";
  if(!adbOn(c))return "Guard active · ADB debugging off";
  return "Active (Guard + Overlay · no root)";
 }
 static void setEnabled(Context c,boolean on){
  SharedPreferences.Editor e=sp(c).edit().putBoolean("enabled",on);
  if(on){e.remove("paused_until").remove("crashes");}
  e.apply();
  if(!on)hideCover();
 }
 static void undoAll(Context c){
  setEnabled(c,false);
  hideCover();
  Home.stockUntil=0;
  Toast.makeText(c,"Instant Home undone · stock Home restored",Toast.LENGTH_LONG).show();
 }
 static void recordStart(Context c){
  if(!enabled(c)||isPaused(c))return;
  long now=System.currentTimeMillis();
  String raw=sp(c).getString("crashes","");
  ArrayList<Long> ts=new ArrayList<>();
  if(!raw.isEmpty())for(String s:raw.split(","))try{long v=Long.parseLong(s);if(now-v<CRASH_WINDOW_MS)ts.add(v);}catch(Exception ignored){}
  ts.add(now);
  StringBuilder sb=new StringBuilder();
  for(int i=0;i<ts.size();i++){if(i>0)sb.append(',');sb.append(ts.get(i));}
  if(ts.size()>=3){
   sp(c).edit().putLong("paused_until",now+PAUSE_MS).putString("crashes","").apply();
   hideCover();
   Toast.makeText(c,"Instant Home paused 1h (crash guard)",Toast.LENGTH_LONG).show();
  }else{
   sp(c).edit().putString("crashes",sb.toString()).apply();
  }
 }
 static void markHealthy(Context c){
  if(!enabled(c))return;
  sp(c).edit().putString("crashes","").apply();
 }
 static void showCover(Context svc){
  if(!enabled(svc)||isPaused(svc))return;
  if(cover!=null){H.removeCallbacks(hideTask);H.postDelayed(hideTask,OVERLAY_MAX_MS);return;}
  try{
   WindowManager wm=(WindowManager)svc.getSystemService(Context.WINDOW_SERVICE);
   if(wm==null)return;
   View v=new View(svc){
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    protected void onDraw(Canvas c){
     c.drawColor(0xff090e1b);
     p.setColor(0x5576ecd1);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(34f);
     p.setTypeface(Typeface.create("sans-serif-light",0));
     c.drawText("Dusk",getWidth()/2f,getHeight()/2f+12f,p);
    }
   };
   WindowManager.LayoutParams lp=new WindowManager.LayoutParams(
    WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,
    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
    PixelFormat.OPAQUE);
   wm.addView(v,lp);
   cover=v;coverWm=wm;
   H.removeCallbacks(hideTask);
   H.postDelayed(hideTask,OVERLAY_MAX_MS);
  }catch(Exception ignored){cover=null;coverWm=null;}
 }
 static void hideCover(){
  H.removeCallbacks(hideTask);
  if(cover!=null&&coverWm!=null){
   try{coverWm.removeView(cover);}catch(Exception ignored){}
  }
  cover=null;coverWm=null;
 }
 static void launchFast(Context c){
  if(enabled(c)&&!isPaused(c))showCover(c);
  Intent in=new Intent(c,Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  if(enabled(c)&&!isPaused(c)){
   try{
    AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
    PendingIntent pi=PendingIntent.getActivity(c,707,in,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    if(am!=null){
     am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP,SystemClock.elapsedRealtime()+10L,pi);
     return;
    }
   }catch(Exception ignored){}
  }
  try{c.startActivity(in);}catch(Exception ignored){}
 }
}

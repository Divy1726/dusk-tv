/* One decoder, shared by the guide and full-screen view. */
function DuskPlayer(onStatus) {
 var av=window.webapis&&window.webapis.avplay, plane=document.getElementById('plane'), video=document.getElementById('native');
 var state='',serial=0,timer,qualityTimer,uri='',fullscreen=false,silent=true,max=true,disabled=false,decoded='',uhd=true;
 var self=this;
 try{uhd=!!webapis.productinfo.isUdPanelSupported();}catch(ignore){}
 function report(s){state=s;onStatus(state,decoded);}
 function layout(){
  var r=fullscreen?[0,0,1920,1080]:[1032,192,816,459],el=av?plane:video;
  el.style.left=(r[0]/19.2)+'%';el.style.top=(r[1]/10.8)+'%';
  el.style.width=(r[2]/19.2)+'%';el.style.height=(r[3]/10.8)+'%';
  if(av&&uri){av.setDisplayRect(r[0],r[1],r[2],r[3]);}
 }
 function sound(){
  var mute=!fullscreen&&silent;
  if(!av){video.muted=mute;return true;}
  try{
   if(mute&&!disabled){av.disableAudioStream();disabled=true;}
   if(!mute&&disabled){av.enableAudioStream();disabled=false;}
   return true;
  }catch(ignore){return false;}
 }
 function describe(){
  var h=0,w=0;
  try{
   if(av){var tr=av.getCurrentStreamInfo();for(var i=0;i<tr.length;i++){
    if(tr[i].type==='VIDEO'){var info=JSON.parse(tr[i].extra_info||'{}');h=+info.Height||+info.height;w=+info.Width||+info.width;}
   }}else{h=video.videoHeight;w=video.videoWidth;}
  }catch(ignore){}
  var q=h>0?(w>=3840&&h>=2160?'4K UHD · '+h+'p':h+'p'):'';
  if(q&&q!==decoded){decoded=q;report(state);}
 }
 function close(){
  serial++;clearTimeout(timer);clearInterval(qualityTimer);
  plane.style.visibility=video.style.visibility='hidden';
  if(av&&uri){
   if(disabled){try{av.enableAudioStream();}catch(ignore){}}
   try{av.stop();}catch(ignore){}try{av.close();}catch(ignore){}
  }else if(!av&&uri){
   video.onplaying=video.onerror=video.onwaiting=video.onended=null;video.pause();video.removeAttribute('src');video.load();
  }
  state='';disabled=false;uri='';decoded='';
 }
 self.stop=function(){close();report('idle');};
 self.pause=function(){
  if(state!=='playing'&&state!=='paused')return;
  var p=state==='playing';
  try{var element=av||video;if(p)element.pause();else element.play();report(p?'paused':'playing');}
  catch(ignore){report(state);}
 };
 self.play=function(url,big,mute,highest,force){
  fullscreen=big;silent=mute;
  if(uri===url&&max===highest&&!force){
   if(state==='loading'&&av&&av.getState()==='IDLE'){report(state);return;}
   try{layout();if(sound()){report(state);return;}}catch(ignore){}
  }
  close();max=highest;uri=url;var n=serial;
  function fail(reason){
   if(n!==serial)return;
   close();report(reason||'error');
  }
  function waiting(){if(n!==serial)return;clearTimeout(timer);timer=setTimeout(function(){fail('timeout');},20000);report('loading');}
  function running(){
   if(n!==serial)return;
   clearTimeout(timer);report('playing');describe();
   clearInterval(qualityTimer);qualityTimer=setInterval(describe,5000);
  }
  waiting();
  if(!av){
   if(!video.canPlayType('application/vnd.apple.mpegurl')){fail('device');return;}
   layout();sound();video.style.visibility='visible';video.onplaying=running;video.onwaiting=waiting;
   video.onerror=video.onended=function(){fail();};video.src=url;
   var task=video.play();if(task&&task.catch)task.catch(function(){fail();});return;
  }
  try{
   av.open(url);layout();
   av.setListener({onbufferingstart:waiting,onbufferingprogress:function(){},
    onbufferingcomplete:function(){if(n===serial&&av.getState()==='PLAYING')running();},
    oncurrentplaytime:function(){if(n===serial&&state==='loading')running();},
    onstreamcompleted:function(){fail('ended');},onerror:function(){fail();},
    onevent:function(){},onsubtitlechange:function(){},ondrmevent:function(){}});
   if(max){
    try{av.setStreamingProperty('ADAPTIVE_INFO','STARTBITRATE=HIGHEST'+(uhd?'|FIXED_MAX_RESOLUTION=3840X2160':''));}
    catch(e){try{av.setStreamingProperty('ADAPTIVE_INFO','STARTBITRATE=HIGHEST');}catch(ignore){}}
   }
   try{av.setDisplayMethod('PLAYER_DISPLAY_MODE_LETTER_BOX');}catch(ignore){}
   av.prepareAsync(function(){
    if(n!==serial)return;
    try{
     layout();if(!sound()){fail(fullscreen?'error':'quiet');return;}
     plane.style.visibility='visible';av.play();running();
    }catch(ignore){fail();}
   },function(){fail();});
  }catch(ignore){fail();}
 };
}


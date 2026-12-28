(function(){
'use strict';
var cv=document.getElementById('guide'),c=cv.getContext('2d'),channels=window.DUSK_CHANNELS,byId={},screenW=1280;
c.scale(1.5,1.5);
var F='Favourites',R='Recent',A='All channels',G='Gujarati',H='Hidden channels',S='Search',M='Customise';
var d={stars:[],recent:[],hidden:[],off:[],order:{},groups:[F,'News','Movies','Entertainment',G,'Sports','Kids','Music',R,A],start:'News',lastGroup:'News',last:'',theme:0,preview:true,mute:true,compact:false,max:true};
var stateKey='dusktv.samsung.1';
try{var saved=JSON.parse(localStorage.getItem(stateKey)||'{}');Object.keys(d).forEach(function(k){if(typeof saved[k]===typeof d[k]&&saved[k]!==null)d[k]=saved[k];});}catch(ignore){}
var themes=['Lagoon','Sunset','Iris','Glacier'],accents=['#76ecd1','#ffbc8d','#c3afff','#91ccff'];
var prevQuery='';
var group=d.start==='Last used'?d.lastGroup:d.start,groups=[],rows=[],count={},pos=0,gi=0,rail=false,full=false,hud=false,info='',query='',keyboard=false,letter=0;
var popup=null,cursor=0,status='idle',quality='',selected='',feedIndex=0,playTimer,hudTimer,infoTimer,numberTimer,num='',sleeping=false;
var images={},fifo=[],paintNext=0;
var player=new DuskPlayer(function(s,q){
 if((s==='error'||s==='timeout'||s==='ended')&&now()&&selected===now().id){
  var list=now().feeds&&now().feeds.length?now().feeds:[now().url];
  if(feedIndex+1<list.length){
   feedIndex++;status='loading';quality='';
   player.play(list[feedIndex],full,d.mute,d.max,true);
   drawSoon();return;
  }
 }
 status=s;quality=q;
 if(s==='playing'&&full&&now()&&selected===now().id&&(d.recent[0]!==selected||d.last!==selected)){
  promote(d.recent,selected);d.recent=d.recent.slice(0,30);d.last=selected;save();
 }
 drawSoon();
});
function save(){try{localStorage.setItem(stateKey,JSON.stringify(d));}catch(e){note('No storage available');}}
function remove(a,x){var i=a.indexOf(x);if(i>=0)a.splice(i,1);}
function promote(a,x){remove(a,x);a.unshift(x);}
function note(s){info=s;clearTimeout(infoTimer);infoTimer=setTimeout(function(){info='';drawSoon();},1800);drawSoon();}
function now(){return rows[pos];}
function drawSoon(){if(!paintNext)paintNext=requestAnimationFrame(function(){paintNext=0;draw();});}
function allgroups(){
 count={};groups=[S];
 function add(k){count[k]=(count[k]||0)+1;}
 channels.forEach(function(x){
  if(d.hidden.indexOf(x.id)>=0){add(H);return;}
  add(A);add(x.group);if(x.guj)add(G);
  if(d.stars.indexOf(x.id)>=0)add(F);if(d.recent.indexOf(x.id)>=0)add(R);
 });
 d.groups.forEach(function(s){if((count[s]||s===F||s===A||s===R)&&d.off.indexOf(s)<0)groups.push(s);});
 if(count[H])groups.push(H);
 groups.push(M);
}
function list(keep){
 allgroups();
 if(groups.indexOf(group)<0||(group===S&&!query))group=A;
 gi=groups.indexOf(group);
 var order=group===F?d.stars:group===R?d.recent:d.order[group]||[];
 rows=channels.filter(function(x){
  var hid=d.hidden.indexOf(x.id)>=0;
  if(group===H)return hid;
  if(hid)return false;
  if(group===F||group===R)return order.indexOf(x.id)>=0;
  return group===A||x.group===group||(group===G&&x.guj)||(group===S&&x.name.toLowerCase().indexOf(query.toLowerCase())>=0);
 });
 if(order.length){
  var rank={};order.forEach(function(id,i){rank[id]=i+1;});
  rows.sort(function(x,y){return (rank[x.id]||10000+x.n)-(rank[y.id]||10000+y.n);});
 }
 pos=Math.max(0,rows.indexOf(byId[keep]));
 if(group!==S&&group!==H)d.lastGroup=group;
 if(!rows.length){full=false;rail=true;}
 save();tune(false);
}
function stop(){clearTimeout(playTimer);selected='';feedIndex=0;player.stop();}
function tune(immediate,retry){
 clearTimeout(playTimer);var item=now();
 if(sleeping||!item||group===H||(!full&&!d.preview)){stop();drawSoon();return;}
 if(selected!==item.id)stop();
 function play(){if(sleeping||item!==now())return;selected=item.id;if(retry)feedIndex=0;var list=item.feeds&&item.feeds.length?item.feeds:[item.url];player.play(list[feedIndex]||item.url,full,d.mute,d.max,retry);}
 if(immediate||selected===item.id)play();else playTimer=setTimeout(play,full?240:480);
 drawSoon();
}
function showHud(){hud=true;clearTimeout(hudTimer);hudTimer=setTimeout(function(){hud=false;drawSoon();},3600);drawSoon();}
function watch(){if(!now())return;if(group===H){menu();return;}full=true;rail=false;showHud();tune(true);}
function browse(){var id=now()&&now().id;full=false;hud=false;rail=false;if(status==='paused')player.pause();list(id);tune(true);}
function star(){
 if(!now()||group===H)return;
 var id=now().id,fav=d.stars.indexOf(id)<0;
 if(fav)promote(d.stars,id);else remove(d.stars,id);
 if(group===F&&!fav)full=false;
 save();list(id);note(fav?'Added to favourites':'Removed from favourites');
}
function openGroup(g){
 if(g===M){menu();return;}
 if(g===S){prevQuery=query;query='';keyboard=true;letter=0;drawSoon();return;}
 group=g;rail=false;list();
}
function choose(title,options){
 info='';popup={title:title,items:options};cursor=0;drawSoon();
}
function moveChannel(index){
 var id=now().id,arr=rows.map(function(x){return x.id;});
 arr.splice(pos,1);arr.splice(Math.max(0,Math.min(arr.length,index)),0,id);
 if(group===F)d.stars=arr;else if(group===R)d.recent=arr;else d.order[group]=arr;
 save();list(id);
}
function menu(){
 if(full)browse();
 var opt=[],id=now()&&now().id,g=rail?groups[gi]:group;
 function add(t,f){opt.push([t,f]);}
 if(!rail&&id){
  if(group===H)add('Restore channel',function(){remove(d.hidden,id);list();});
  else{
   add(d.stars.indexOf(id)<0?'Add favourite':'Remove favourite',star);
   add('Pin channel to top',function(){moveChannel(0);});
   add('Move channel up',function(){moveChannel(pos-1);});
   add('Move channel down',function(){moveChannel(pos+1);});
   add('Hide channel',function(){d.hidden.push(id);list();});
  }
 }
 add('Find a channel',function(){openGroup(S);});
 add('Quality   /   '+(d.max?'Max':'Auto'),function(){d.max=!d.max;save();tune(true,true);note(d.max?'Max quality':'Auto quality');});
 add('Theme   /   '+themes[d.theme],function(){choose('Colour theme',themes.map(function(s,i){return [s,function(){d.theme=i;save();}];}));});
 add('Start on   /   '+d.start,function(){choose('Start on',['Last used'].concat(groups.filter(function(x){return x!==M&&x!==H&&x!==S;})).map(function(x){return [x,function(){d.start=x;save();note('Start on '+x);}];}));});
 function toggle(label,k){add(label+'   /   '+(d[k]?'On':'Off'),function(){d[k]=!d[k];save();tune(true);note(label+(d[k]?' on':' off'));});}
 toggle('Preview','preview');toggle('Mute preview','mute');toggle('Compact rows','compact');
 if(d.groups.indexOf(g)>=0){
  function reorder(idx){remove(d.groups,g);d.groups.splice(idx,0,g);list(id);gi=groups.indexOf(g);}
  add('Move '+g+' to top',function(){reorder(0);});
  add('Move '+g+' down',function(){var ix=d.groups.indexOf(groups[groups.indexOf(g)+1]);if(ix>=0)reorder(ix);});
  if(g!==A)add('Hide '+g+' group',function(){d.off.push(g);list(id);});
 }
 if(d.off.length)add('Restore groups',function(){d.off=[];list(id);});
 if(d.hidden.length)add('Hidden channels',function(){openGroup(H);});
 add('Clear recent channels',function(){d.last='';d.recent=[];list(id);});
 add('Reset layout',function(){choose('Keep favourites?',[['Cancel',function(){}],['Reset order and visibility',function(){
  d.groups=[F,'News','Movies','Entertainment',G,'Sports','Kids','Music',R,A];d.order={};d.hidden=[];d.off=[];d.start='News';setup();openGroup('News');
 }]]);});
 add('Remote guide',help);
 add('Exit Dusk TV',exit);
 choose(rail?g:now()?now().name:'Dusk TV',opt);
}
function help(){
 choose('Remote guide',['Left   ·   Channel groups','Right   ·   Customise','OK   ·   Full screen','Hold OK   ·   Favourite','Up / Down   ·   Channels','Back   ·   Return','Red   ·   Favourite','Green   ·   Search','Yellow   ·   Groups','Blue   ·   Customise','0–9   ·   Channel number'].map(function(t){return [t,function(){}];}));
}
function exit(){stop();try{tizen.application.getCurrentApplication().exit();}catch(e){note('Exit is available on Samsung TV');}}
var keys='ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789'.split('').concat(['Space','Erase','Find','Cancel']);
function type(k){
 if(k==='Cancel'){keyboard=false;query=prevQuery;gi=groups.indexOf(group);}
 else if(k==='Find'){keyboard=false;rail=false;group=query?S:A;list();}
 else if(k==='Erase')query=query.slice(0,-1);
 else if(query.length<35)query+=k==='Space'?' ':k;
 drawSoon();
}
function enter(){
 if(keyboard){type(keys[letter]);return;}
 if(popup){var cb=popup.items[cursor][1];popup=null;cb();drawSoon();return;}
 if(full){if(status==='playing'||status==='paused'||status==='loading')showHud();else tune(true,true);return;}
 if(rail)openGroup(groups[gi]);else watch();
}
function back(){
 if(keyboard)type('Cancel');
 else if(popup)popup=null;
 else if(num){clearTimeout(numberTimer);num='';}
 else if(full)browse();
 else if(rail){rail=false;gi=groups.indexOf(group);}
 else if(group===S||group===H)openGroup(A);
 else choose('Exit Dusk TV?',[['Keep watching',function(){}],['Exit',exit]]);
 drawSoon();
}
var down=false,held=false,longTimer,lastKey=0,lastBack=0;
function press(k){
 if(k===10009||k===27||k===8||k===461){
  var time=Date.now();if(time-lastBack<150)return;lastBack=time;back();return;
 }
 if(k===13){enter();return;}
 var step=k===38||k===427?-1:1;
 if(keyboard){
  if(k===37||k===39)letter=(letter+(k===37?39:1))%40;
  if(k===38||k===40)letter=(letter+step*8+40)%40;
  if(k>=48&&k<=57)type(String.fromCharCode(k));
 }else if(popup){
  if(k===38||k===40)cursor=(cursor+step+popup.items.length)%popup.items.length;
  if(k===37)popup=null;else if(k===39)enter();
 }else if(k>=48&&k<=57){
  num=(num+String.fromCharCode(k)).slice(-3);clearTimeout(numberTimer);
  numberTimer=setTimeout(function(){var n=+num;num='';if(n>0&&n<=rows.length){pos=n-1;watch();}else note('Number outside this list');},950);
 }else if(k===38||k===40||k===427||k===428){
  if(rail&&k<100)gi=(gi+step+groups.length)%groups.length;
  else if(rows.length){rail=false;pos=(pos+step+rows.length)%rows.length;tune(false);if(full)showHud();}
 }else if(k===37||k===10073||k===405){
  if(full)browse();else{rail=true;gi=groups.indexOf(group);}
 }else if(k===39&&rail)enter();
 else if(k===39||k===406||k===10135||k===77)menu();
 else if(k===403||k===70)star();
 else if(k===404||k===10225){if(full)browse();openGroup(S);}
 else if(k===413&&full)browse();
 else if(k===457){if(full)showHud();else help();}
 else if(k===10252||k===415||k===19||k===32){
  if(!full)watch();else if(!((k===415&&status==='playing')||(k===19&&status==='paused'))){player.pause();showHud();}
 }
 drawSoon();
}
document.addEventListener('keydown',function(e){
 var k=e.keyCode;if([447,448,449,10182].indexOf(k)>=0)return;
 e.preventDefault();
 if(k===13){
  if(down)return;down=true;held=false;
  longTimer=setTimeout(function(){if(down&&!keyboard&&!popup){held=true;if(rail)menu();else star();}},600);
  return;
 }
 if(e.repeat&&[37,38,39,40,427,428].indexOf(k)<0)return;
 press(k);
});
document.addEventListener('keyup',function(e){if(e.keyCode===13){clearTimeout(longTimer);if(down&&!held)enter();down=false;}});
document.addEventListener('tizenhwkey',function(e){if(e.keyName==='back')press(10009);});
document.addEventListener('visibilitychange',function(){
 sleeping=document.hidden;clearTimeout(longTimer);down=false;
 if(sleeping)stop();else tune(true);
});
window.addEventListener('pagehide',stop);
try{['ColorF0Red','ColorF1Green','ColorF2Yellow','ColorF3Blue','ChannelUp','ChannelDown','ChannelList','MediaPlayPause','MediaPlay','MediaPause','MediaStop','Tools','Info','Search','0','1','2','3','4','5','6','7','8','9'].forEach(function(name){try{tizen.tvinputdevice.registerKey(name);}catch(ignore){}});}catch(ignore){}
var white='#f2f6fd',soft='#afbed0',dim='#92a3b8',ink='#08161c',accent;
function rect(x,y,w,h,r,col){
 c.fillStyle=col;c.beginPath();c.moveTo(x+r,y);c.arcTo(x+w,y,x+w,y+h,r);c.arcTo(x+w,y+h,x,y+h,r);c.arcTo(x,y+h,x,y,r);c.arcTo(x,y,x+w,y,r);c.closePath();c.fill();
}
function text(s,x,y,z,col,width,bold,align){
 c.fillStyle=col;c.font=(bold?'bold ':'')+z+'px Arial, sans-serif';c.textAlign=align||'left';
 if(width&&c.measureText(s).width>width){while(s.length>1&&c.measureText(s+'…').width>width)s=s.slice(0,-1);s+='…';}
 c.fillText(s,x,y);
}
function icon(s,x,y,col){
 c.lineWidth=2;c.strokeStyle=col;c.beginPath();
 if(s===S){c.arc(x-2,y-2,7,0,Math.PI*2);c.moveTo(x+3,y+3);c.lineTo(x+9,y+9);}
 else if(s===F){return text('★',x,y+7,23,col,0,false,'center');}
 else if(s===M){for(var i=-1;i<2;i++){c.moveTo(x-9,y+i*6);c.lineTo(x+9,y+i*6);rect(x-2+i*4,y+i*6-2,4,4,1,col);}return;}
 else if(s===A){for(var j=0;j<4;j++)c.rect(x-9+(j%2)*11,y-9+Math.floor(j/2)*11,7,7);}
 else if(s==='News'||s==='Movies'||s==='Entertainment'){
  c.rect(x-10,y-7,20,14);
  if(s==='News'){c.moveTo(x-6,y-2);c.lineTo(x+6,y-2);c.moveTo(x-6,y+2);c.lineTo(x+1,y+2);}
  else{c.moveTo(x-2,y-4);c.lineTo(x+4,y);c.lineTo(x-2,y+4);c.closePath();}
 }else if(s==='Music'){return text('♫',x,y+7,23,col,0,false,'center');}
 else{c.arc(x,y,9,0,Math.PI*2);if(s===R){c.moveTo(x,y-6);c.lineTo(x,y);c.lineTo(x+4,y+3);}else{c.moveTo(x-9,y);c.lineTo(x+9,y);c.moveTo(x,y-9);c.bezierCurveTo(x+6,y-8,x+6,y+8,x,y+9);c.bezierCurveTo(x-6,y+8,x-6,y-8,x,y-9);}}
 c.stroke();
}
function logo(st,x,y,height){
 var image=images[st.logo];
 if(st.logo&&!image){
  image=images[st.logo]=new Image();image.onload=drawSoon;image.src='logos/'+st.logo+'.webp';
  fifo.push(st.logo);if(fifo.length>60)delete images[fifo.shift()];
 }
 if(image&&image.naturalWidth){
  rect(x-30,y-height/2,60,height,8,'#f2f5fc');var scale=Math.min(54/image.naturalWidth,(height-5)/image.naturalHeight);
  var w=image.naturalWidth*scale,h=image.naturalHeight*scale;c.drawImage(image,x-w/2,y-h/2,w,h);
 }else{
  rect(x-23,y-19,46,38,9,'#304961');
  text(st.name.slice(0,2).toUpperCase(),x,y+6,15,white,40,true,'center');
 }
}
function videoBox(){
 var x=full?0:688,y=full?0:128,w=full?1280:544,h=full?720:306;
 var active=now()&&selected===now().id&&['playing','paused'].indexOf(status)>=0;
 if(active){
  c.globalCompositeOperation='destination-out';rect(x,y,w,h,full?0:18,'#000');c.globalCompositeOperation='source-over';
  if(status==='playing')return;
 }else rect(x,y,w,h,full?0:18,'#070d15');
 var label={loading:'Connecting…',quiet:'Press OK to watch',device:'Playback requires a compatible TV',paused:'Paused',timeout:'Connection timed out',error:'Stream unavailable',ended:'Stream ended'}[status]||(!now()?'Choose a channel':group===H?'Hidden channel':!d.preview?'Press OK to watch':'Tuning…');
 if(active)rect(x+w/2-74,y+h/2-26,148,52,26,'rgba(7,13,21,.85)');
 text(label,x+w/2,y+h/2+5,19,white,w-25,false,'center');
 if(['error','timeout','ended'].indexOf(status)>=0)text('OK to retry   /   Up or down to switch',x+w/2,y+h/2+40,16,soft,w-25,false,'center');
}
function draw(){
 accent=accents[d.theme]||accents[0];
 c.clearRect(0,0,1280,720);
 var i,y,x,st=now(),g,fg,pick,ix;
 var res=quality||(st&&st.quality?'Source '+st.quality:'');
 if(full&&st){
  videoBox();
  if(hud||status==='paused'){
   var shadow=c.createLinearGradient(0,455,0,698);shadow.addColorStop(0,'rgba(4,8,16,0)');shadow.addColorStop(1,'rgba(4,8,16,.97)');
   rect(0,455,1280,265,0,shadow);
   logo(st,88,616,50);text(group.toUpperCase()+'    /    '+(pos+1)+' OF '+rows.length+'    /    '+res+'    '+(d.max?'MAX':'AUTO'),139,592,16,accent,970,true);
   text(st.name,138,639,38,white,968,true);
   text('Left   Browse       •       Hold OK   Favourite       •       Right   Settings',140,680,18,soft);
   if(d.stars.indexOf(st.id)>=0)text('★',1184,632,37,accent);
  }
 }else{
  var bg=c.createLinearGradient(0,0,0,720);bg.addColorStop(0,'#111d30');bg.addColorStop(1,'#080d17');rect(0,0,1280,720,0,bg);
  c.save();c.globalAlpha=0.16;var glow=c.createRadialGradient(1060,75,10,1060,75,680);glow.addColorStop(0,accent);glow.addColorStop(1,'rgba(3,8,18,0)');rect(0,0,1280,720,0,glow);c.restore();
  rect(0,0,266,720,0,'rgba(2,9,20,.35)');rect(266,36,1,594,0,'rgba(255,255,255,.1)');
  c.fillStyle=accent;c.beginPath();c.arc(62,60,16,Math.PI,Math.PI*2);c.fill();rect(44,63,36,3,1,accent);rect(50,69,24,2,1,accent);
  text('Dusk TV',91,69,27,white,160,true);
  text(group===S?'“'+query+'”':group,300,70,32,white,263,true);
  text((rows.length?pos+1:0)+'  /  '+rows.length,648,68,16,soft,91,false,'right');
  var t=new Date(),hr=t.getHours();text((hr%12||12)+':'+('0'+t.getMinutes()).slice(-2)+(hr>=12?' PM':' AM'),1230,68,22,white,200,false,'right');
  var from=Math.max(0,Math.min(gi-4,groups.length-11));
  for(i=from;i<Math.min(from+11,groups.length);i++){
   g=groups[i];pick=rail&&i===gi;y=124+(i-from)*47;fg=pick?ink:g===group?accent:soft;
   if(pick||g===group){c.globalAlpha=pick?1:0.12;rect(29,y-21,221,42,11,accent);c.globalAlpha=1;}
   icon(g,59,y,fg);text(g,82,y+6,17,fg,126,pick||group===g);
   if(g!==S&&g!==M)text(''+(count[g]||0),235,y+5,14,pick?ink:g===group?accent:dim,35,false,'right');
  }
  var size=d.compact?10:8,step=d.compact?52:65,offset=Math.max(0,Math.min(pos-Math.floor(size/2),rows.length-size));
  if(!rows.length){text('No channels here yet',302,170,22,white,355,true);text(group===F?'Hold OK on a channel to add it.':'Press left to choose a group.',302,206,17,soft);}
  for(i=offset;i<Math.min(offset+size,rows.length);i++){
   var item=rows[i];y=101+step*(i-offset);var mid=y+(step-6)/2;
   pick=i===pos&&!rail;fg=pick?ink:white;
   if(i===pos)rect(288,y,369,step-6,14,pick?accent:'rgba(255,255,255,.13)');
   else rect(302,y+step-3,342,1,0,'rgba(255,255,255,.075)');
   text(String(i+1),331,mid+5,15,pick?'#21504f':dim,34,false,'right');
   logo(item,371,mid,d.compact?39:47);
   text(item.name,412,mid+6,17,fg,200,true);
   if(d.stars.indexOf(item.id)>=0)icon(F,632,mid,pick?ink:accent);
   else if(i===pos)for(ix=0;ix<4;ix++){var bh=[8,18,13,6][ix];rect(622+ix*5,mid-bh/2,3,bh,1,pick?ink:accent);}
  }
  if(rows.length>size)rect(664,102+Math.round(offset*485/(rows.length-size)),3,23,1,'#647382');
  rect(692,101,9,9,4,accent);text('PREVIEW',709,110,14,accent,180,true);
  text(d.preview?(d.mute?'Muted':'Sound on'):'Off',1230,110,15,soft,180,false,'right');
  videoBox();
  if(st){
   text(st.group.toUpperCase()+(res?'    /    '+res:'')+'    /    '+(d.max?'MAX':'AUTO'),690,474,15,accent,530,true);
   text(st.name,687,523,33,white,540,true);
   if(group===H)text('OK to restore channel',690,579,17,white);
   else{
    rect(688,551,169,45,22,white);text('▶   Watch now',712,580,17,ink,134,true);
    var fav=d.stars.indexOf(st.id)>=0;icon(F,894,573,fav?accent:soft);
    text(fav?'In favourites':'Hold OK to favourite',915,579,17,fav?accent:soft);
   }
  }
  rect(40,638,1192,1,0,'rgba(255,255,255,.14)');
  text('←   Groups',48,681,17,soft,176,true);text('↑ ↓   Browse',298,681,17,soft,172,true);
  text('OK   '+(rail?'Select':'Watch'),489,681,17,soft,152,true);text(rail?'Hold OK   Customise':'→   Customise',690,681,17,white,230,true);
  text('Back   /   '+(rail?'Channels':'Exit'),1228,681,17,soft,250,false,'right');
 }
 if(popup||keyboard)rect(0,0,1280,720,0,'rgba(3,7,15,.64)');
 if(popup){
  rect(760,0,520,720,0,'#101a2b');text(popup.title,805,66,27,accent,429,true);
  var base=Math.max(0,Math.min(cursor-4,popup.items.length-10));
  for(i=base;i<Math.min(base+10,popup.items.length);i++){
   y=94+(i-base)*58;
   if(i===cursor)rect(787,y,463,52,13,accent);
   text(popup.items[i][0],807,y+34,20,i===cursor?ink:white,420,i===cursor);
  }
  text((cursor+1)+' / '+popup.items.length+'     ·     Back to close',810,696,16,soft);
 }
 if(keyboard){
  rect(194,92,892,536,28,'#101b2d');text('Search all channels',244,155,26,accent,670,true);
  rect(240,178,800,60,12,'#07101f');text(query||'Channel name',258,217,22,query?white:dim,760);
  for(i=0;i<40;i++){x=240+(i%8)*101;y=263+Math.floor(i/8)*63;
   rect(x,y,92,54,10,i===letter?accent:'#24324a');text(keys[i],x+46,y+34,19,i===letter?ink:white,90,true,'center');}
  text('OK   Type       •       Select Find to search       •       Back   Cancel',245,601,16,soft);
 }
 if(info||num){rect(392,596,496,58,21,'#26364d');text(num?'Channel '+num:info,640,632,19,white,462,true,'center');}
}
function setup(){
 channels.forEach(function(st,i){byId[st.id]=st;st.n=i;if(d.groups.indexOf(st.group)<0)d.groups.push(st.group);});
}
setup();list(d.start==='Last used'?d.last:'');setInterval(function(){if(!sleeping&&!full)drawSoon();},30000);
}());

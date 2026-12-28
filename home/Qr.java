package in.div.home;

import android.graphics.*;

/**
 * Tiny offline QR Code generator (Byte mode, EC Level L, Versions 1-3)
 * Zero external dependencies — fits URLs up to 53 bytes (e.g. "http://192.168.0.101:8787").
 */
final class Qr {
 private static final int[] EXP=new int[512],LOG=new int[256];
 static {
  int x=1;
  for(int i=0;i<255;i++){EXP[i]=x;LOG[x]=i;x<<=1;if((x&0x100)!=0)x^=0x11d;}
  for(int i=255;i<512;i++)EXP[i]=EXP[i-255];
 }
 private static int gfMul(int a,int b){return(a==0||b==0)?0:EXP[LOG[a]+LOG[b]];}
 private static int[] rsGen(int deg){
  int[] g=new int[]{1};
  for(int i=0;i<deg;i++){
   int[] ng=new int[g.length+1];
   for(int j=0;j<g.length;j++){ng[j]^=g[j];ng[j+1]^=gfMul(g[j],EXP[i]);}
   g=ng;
  }
  return g;
 }
 private static byte[] rsRem(byte[] data,int ecLen){
  int[] gen=rsGen(ecLen);
  int[] rem=new int[ecLen];
  for(byte b:data){
   int f=(b&0xff)^rem[0];
   System.arraycopy(rem,1,rem,0,ecLen-1);
   rem[ecLen-1]=0;
   for(int i=0;i<ecLen;i++)rem[i]^=gfMul(gen[i+1],f);
  }
  byte[] out=new byte[ecLen];
  for(int i=0;i<ecLen;i++)out[i]=(byte)rem[i];
  return out;
 }

 static Bitmap encode(String text,int px){
  byte[] raw=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
  // Version 1-3 capacities (Byte mode, EC L): V1=17, V2=32, V3=53
  int ver=raw.length<=17?1:raw.length<=32?2:3;
  int size=17+ver*4;
  int dataCw=ver==1?19:ver==2?34:55;
  int ecCw=ver==1?7:ver==2?10:15;
  if(raw.length>dataCw-2)raw=java.util.Arrays.copyOf(raw,dataCw-2);

  // Bit buffer
  int totalBits=dataCw*8;
  boolean[] bits=new boolean[totalBits];
  int bp=0;
  bp=put(bits,bp,0x4,4); // Byte mode
  bp=put(bits,bp,raw.length,8);
  for(byte b:raw)bp=put(bits,bp,b&0xff,8);
  bp=put(bits,bp,0,Math.min(4,totalBits-bp));
  while(bp%8!=0&&bp<totalBits)bits[bp++]=false;
  int pad=0;
  while(bp<totalBits){bp=put(bits,bp,(pad++%2==0)?0xec:0x11,8);}
  byte[] data=new byte[dataCw];
  for(int i=0;i<dataCw;i++){
   int v=0;for(int j=0;j<8;j++)v=(v<<1)|(bits[i*8+j]?1:0);data[i]=(byte)v;
  }
  byte[] ec=rsRem(data,ecCw);
  byte[] all=new byte[dataCw+ecCw];
  System.arraycopy(data,0,all,0,dataCw);
  System.arraycopy(ec,0,all,dataCw,ecCw);

  int[][] m=new int[size][size]; // 0=empty, 1=white, 2=black
  finder(m,0,0);finder(m,size-7,0);finder(m,0,size-7);
  if(ver>=2)align(m,size-7,size-7);
  for(int i=8;i<size-8;i++){set(m,i,6,i%2==0);set(m,6,i,i%2==0);}
  set(m,8,size-8,true); // dark module
  // Reserve format info
  for(int i=0;i<9;i++){if(m[8][i]==0)m[8][i]=1;if(m[i][8]==0)m[i][8]=1;}
  for(int i=size-8;i<size;i++){if(m[8][i]==0)m[8][i]=1;if(m[i][8]==0)m[i][8]=1;}

  // Place data bits (zigzag)
  int bi=0,dir=-1;
  for(int x=size-1;x>0;x-=2){
   if(x==6)x--;
   for(int row=0;row<size;row++){
    int y=dir<0?size-1-row:row;
    for(int c=0;c<2;c++){
     int cx=x-c;
     if(m[y][cx]!=0)continue;
     boolean bit=false;
     if(bi<all.length*8)bit=((all[bi/8]>>(7-(bi%8)))&1)==1;
     bi++;
     // Mask 0: (y+cx)%2==0
     if((y+cx)%2==0)bit=!bit;
     m[y][cx]=bit?2:1;
    }
   }
   dir=-dir;
  }
  // Format info for EC L (01) + Mask 0 (000) -> 0x77c4 (15 bits)
  int fmt=0x77c4;
  for(int i=0;i<15;i++){
   boolean b=((fmt>>i)&1)==1;
   if(i<6)set(m,i,8,b);
   else if(i<8)set(m,i+1,8,b);
   else set(m,size-15+i,8,b);
   if(i<8)set(m,8,size-1-i,b);
   else if(i<9)set(m,8,15-i,b);
   else set(m,8,15-i-1,b);
  }

  int q=3,tot=size+q*2;
  Bitmap bmp=Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888);
  Canvas cv=new Canvas(bmp);cv.drawColor(Color.WHITE);
  Paint pt=new Paint();pt.setColor(0xff0b101d);
  float cell=px/(float)tot;
  for(int y=0;y<size;y++)for(int x=0;x<size;x++)
   if(m[y][x]==2)cv.drawRect((x+q)*cell,(y+q)*cell,(x+q+1)*cell,(y+q+1)*cell,pt);
  return bmp;
 }
 private static int put(boolean[] b,int p,int val,int len){
  for(int i=len-1;i>=0;i--)if(p<b.length)b[p++]=((val>>i)&1)==1;return p;
 }
 private static void set(int[][] m,int x,int y,boolean black){m[y][x]=black?2:1;}
 private static void finder(int[][] m,int ox,int oy){
  for(int y=-1;y<=7;y++)for(int x=-1;x<=7;x++){
   int gx=ox+x,gy=oy+y;if(gx<0||gy<0||gx>=m.length||gy>=m.length)continue;
   boolean edge=x>=0&&x<=6&&y>=0&&y<=6;
   boolean black=edge&&(x==0||x==6||y==0||y==6||(x>=2&&x<=4&&y>=2&&y<=4));
   m[gy][gx]=black?2:1;
  }
 }
 private static void align(int[][] m,int cx,int cy){
  for(int y=-2;y<=2;y++)for(int x=-2;x<=2;x++){
   boolean black=Math.abs(x)==2||Math.abs(y)==2||(x==0&&y==0);
   m[cy+y][cx+x]=black?2:1;
  }
 }
}

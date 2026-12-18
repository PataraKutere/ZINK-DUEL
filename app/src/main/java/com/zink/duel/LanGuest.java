package com.zink.duel;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/** Android-compatible native WebSocket client; no browser or internet is required. */
final class LanGuest implements AutoCloseable {
 private static final int MAX=262144;
 private final LanCode code;private final LanRoom.Events events;
 private final ArrayBlockingQueue<byte[]> outgoing=new ArrayBlockingQueue<>(32);
 private final SecureRandom random=new SecureRandom();
 private volatile Socket socket;private volatile boolean closed,connected;
 private volatile OutputStream output;private Thread reader,writer;
 LanGuest(LanCode code,LanRoom.Events events){this.code=code;this.events=events;}
 synchronized void start(){if(closed||reader!=null)return;reader=new Thread(this::run,"zink-lan-guest");reader.setDaemon(true);reader.start();}
 private void run(){
  boolean opened=false;
  try{
   Socket s=new Socket();socket=s;if(closed){s.close();return;}
   s.connect(new InetSocketAddress(code.address,code.port),5000);s.setTcpNoDelay(true);s.setSoTimeout(35000);
   InputStream in=new BufferedInputStream(s.getInputStream());OutputStream out=new BufferedOutputStream(s.getOutputStream());output=out;
   byte[] nonce=new byte[16];random.nextBytes(nonce);String key=Base64.getEncoder().encodeToString(nonce);
   String host=code.address.getHostAddress()+":"+code.port;
   String req="GET /native/"+code.value+" HTTP/1.1\r\nHost: "+host+"\r\nOrigin: "+code.origin()+"\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: "+key+"\r\nSec-WebSocket-Version: 13\r\n\r\n";
   out.write(req.getBytes(StandardCharsets.US_ASCII));out.flush();
   String[] lines=readHeader(in).split("\r\n");String status=lines[0];if(!status.startsWith("HTTP/1.1 101 ")){if(status.contains(" 404 "))throw new IOException("Oda kodu hatalı veya oda kapanmış");if(status.contains(" 409 "))throw new IOException("Oda dolu");if(status.contains(" 403 "))throw new IOException("Oda bağlantıyı kabul etmedi");throw new IOException("Odaya bağlanılamadı");}
   Map<String,String> h=new HashMap<>();for(int i=1;i<lines.length;i++){int j=lines[i].indexOf(':');if(j>0)h.put(lines[i].substring(0,j).toLowerCase(Locale.ROOT),lines[i].substring(j+1).trim());}
   String expected=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
   if(!expected.equals(h.get("sec-websocket-accept"))||!"websocket".equalsIgnoreCase(h.get("upgrade")))throw new IOException("Geçersiz oda cevabı");
   if(closed)return;s.setSoTimeout(30000);connected=true;opened=true;
   writer=new Thread(()->{try{while(!closed){byte[] b=outgoing.poll(1,TimeUnit.SECONDS);if(b!=null)frame(out,1,b);}}catch(Exception e){if(!closed)try{s.close();}catch(IOException ignored){}}},"zink-lan-guest-writer");writer.setDaemon(true);writer.start();
   events.event("lan-open","");
   ByteArrayOutputStream fragments=null;
   while(!closed){
    int a=read(in),b=read(in),op=a&15;boolean fin=(a&128)!=0;
    if((a&112)!=0||(b&128)!=0)throw new IOException("frame");
    long size=b&127;if(size==126)size=(read(in)<<8)|read(in);else if(size==127){size=0;for(int i=0;i<8;i++){size=(size<<8)|read(in);if(size>MAX||size<0)throw new IOException("frame size");}}
    if(size>MAX||(op>=8&&(!fin||size>125)))throw new IOException("frame size");
    byte[] bytes=readBytes(in,(int)size);
    if(op==8){connected=false;if(bytes.length!=1)frame(out,8,bytes);break;}
    if(op==9){frame(out,10,bytes);continue;}if(op==10)continue;
    if(op==1&&fragments==null)fragments=new ByteArrayOutputStream();else if(op!=0||fragments==null)throw new IOException("frame type");
    if(fragments.size()+bytes.length>MAX)throw new IOException("message size");fragments.write(bytes);
    if(fin){events.event("lan-message",fragments.toString("UTF-8"));fragments=null;}
   }
  }catch(Exception e){if(!closed&&!opened){String message=e instanceof SocketTimeoutException?"Odaya ulaşılamadı veya bağlantı süresi doldu":e instanceof ConnectException?"Odaya ulaşılamadı · aynı Wi-Fi ve oda kodunu kontrol edin":e.getMessage();events.event("lan-error",message==null?"Oda bağlantısı kurulamadı":message);}}
  finally{boolean notify=!closed;shutdown();if(notify&&opened)events.event("lan-close","");}
 }
 boolean send(String s){if(!connected||closed||s==null||s.length()>MAX)return false;byte[] data=s.getBytes(StandardCharsets.UTF_8);if(data.length>MAX)return false;if(!outgoing.offer(data)){events.event("lan-error","Yerel bağlantı kuyruğu doldu");shutdown();return false;}return true;}
 private static String readHeader(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();int state=0;while(b.size()<8192){int c=read(in);b.write(c);state=state==0&&c==13?1:state==1&&c==10?2:state==2&&c==13?3:state==3&&c==10?4:c==13?1:0;if(state==4)return b.toString("US-ASCII");}throw new IOException("header");}
 private static int read(InputStream in)throws IOException{int b=in.read();if(b<0)throw new EOFException();return b;}
 private static byte[] readBytes(InputStream in,int n)throws IOException{byte[] b=new byte[n];for(int p=0;p<n;){int r=in.read(b,p,n-p);if(r<0)throw new EOFException();p+=r;}return b;}
 private void frame(OutputStream out,int op,byte[] b)throws IOException{synchronized(out){out.write(128|op);int n=b.length;if(n<126)out.write(128|n);else if(n<=65535){out.write(128|126);out.write(n>>8);out.write(n);}else{out.write(128|127);for(int k=7;k>=0;k--)out.write((int)(((long)n)>>(8*k))&255);}byte[] mask=new byte[4];random.nextBytes(mask);out.write(mask);byte[] data=new byte[n];for(int i=0;i<n;i++)data[i]=(byte)(b[i]^mask[i&3]);out.write(data);out.flush();}}
 private synchronized void shutdown(){if(closed)return;closed=true;connected=false;Socket s=socket;if(s!=null)try{s.close();}catch(IOException ignored){}if(writer!=null)writer.interrupt();outgoing.clear();}
 @Override public void close(){shutdown();}
}


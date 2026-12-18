package com.zink.duel;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.Base64;

/** Opt-in, short-lived, single-peer LAN game server. Never serves account data. */
final class LanRoom implements AutoCloseable {
 interface Events { void event(String kind,String value); }
 private final byte[] page;
 private final Events events;
 private final String token;
 private final LanCode roomCode;
 private final ServerSocket server;
 private final String address;
 private final ExecutorService pool=Executors.newFixedThreadPool(3);
 private final ArrayBlockingQueue<String> outgoing=new ArrayBlockingQueue<>(32);
 private final Set<Socket> clients=Collections.synchronizedSet(new HashSet<>());
 private volatile boolean closed=false;
 private volatile Socket peer;
 private volatile boolean approved=false;
 private volatile boolean connected=false;
 private final CountDownLatch approval=new CountDownLatch(1);
 synchronized void approve(){if(!closed&&peer!=null){approved=true;approval.countDown();}}
 synchronized void reject(){if(!approved)approval.countDown();}
 private final long expires=System.currentTimeMillis()+300000;
 LanRoom(byte[] page, Events events)throws Exception {this(page,events,pickAddress());}
 LanRoom(byte[] page, Events events, InetAddress ip)throws Exception {
  this.page=page;this.events=events;
  byte[] secret=new byte[18];new SecureRandom().nextBytes(secret);token=Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
  if(ip==null)throw new IOException("No Wi-Fi IPv4 address");
  address=ip.getHostAddress();ServerSocket bound=null;for(int p=LanCode.BASE_PORT;p<LanCode.BASE_PORT+LanCode.PORT_COUNT;p++){ServerSocket candidate=new ServerSocket();try{candidate.setReuseAddress(true);candidate.bind(new InetSocketAddress(ip,p),4);bound=candidate;break;}catch(IOException e){try{candidate.close();}catch(IOException ignored){}}}if(bound==null)throw new IOException("No LAN port available");server=bound;server.setSoTimeout(1000);roomCode=LanCode.create(ip,server.getLocalPort());
 }
 private static InetAddress pickAddress()throws Exception{
  Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();if(all==null)return null;
  InetAddress best=null;int score=-1;
  while(all.hasMoreElements()){NetworkInterface n=all.nextElement();if(!n.isUp()||n.isLoopback()||n.isPointToPoint())continue;
   String name=n.getName().toLowerCase(Locale.ROOT);if(!(name.startsWith("wlan")||name.startsWith("swlan")||name.startsWith("ap")||name.startsWith("wifi")||name.startsWith("softap")||name.startsWith("eth")))continue;
   for(InetAddress a:Collections.list(n.getInetAddresses()))if(a instanceof Inet4Address&&a.isSiteLocalAddress()){int rank=(name.startsWith("ap")||name.startsWith("softap")||name.startsWith("swlan"))?3:name.startsWith("wlan")?2:1;if(rank>score){best=a;score=rank;}}
  }return best;
 }
 String url(){return "http://"+address+":"+server.getLocalPort()+"/join/"+token;}
 boolean canInvite(){return !closed&&peer==null&&System.currentTimeMillis()<expires;}
 String serviceToken(){return token;}
 String code(){return roomCode.value;}
 int port(){return server.getLocalPort();}
 String origin(){return "http://"+address+":"+server.getLocalPort();}
 void start(){events.event("lan-url",url());pool.execute(this::acceptLoop);}
 private void acceptLoop(){try{while(!closed){if(peer==null&&System.currentTimeMillis()>expires){events.event("lan-error","Oda süresi doldu");close();break;}try{Socket s=server.accept();if((!s.getInetAddress().isSiteLocalAddress()&&!(s.getInetAddress().isLoopbackAddress()&&server.getInetAddress().isLoopbackAddress()))||clients.size()>=3){s.close();continue;}clients.add(s);s.setSoTimeout(5000);s.setTcpNoDelay(true);pool.execute(()->serve(s));}catch(SocketTimeoutException ignored){}}}catch(Exception e){if(!closed){events.event("lan-error","Yerel sunucu kapandı");close();}}}
 private static String headers(InputStream in)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();int state=0;
  while(b.size()<8192){int c=in.read();if(c<0)throw new EOFException();b.write(c);state=(state==0&&c==13)?1:(state==1&&c==10)?2:(state==2&&c==13)?3:(state==3&&c==10)?4:c==13?1:0;if(state==4)return b.toString("US-ASCII");}
  throw new IOException("headers");
 }
 private void http(OutputStream out,int status,String reason,String type,byte[] body)throws IOException{
  out.write(("HTTP/1.1 "+status+" "+reason+"\r\nContent-Type: "+type+"\r\nContent-Length: "+body.length+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src 'self' data: blob:; connect-src 'self' ws://"+address+":"+server.getLocalPort()+"; worker-src 'none'; frame-ancestors 'none'\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
 }
 private void serve(Socket s){
  boolean attached=false;
  try{
   InputStream in=new BufferedInputStream(s.getInputStream());OutputStream out=new BufferedOutputStream(s.getOutputStream());
   String[] lines=headers(in).split("\r\n");String[] first=lines[0].split(" ");if(first.length!=3||!first[0].equals("GET"))return;
   Map<String,String> h=new HashMap<>();for(int i=1;i<lines.length;i++){int c=lines[i].indexOf(':');if(c>0)h.put(lines[i].substring(0,c).toLowerCase(Locale.ROOT),lines[i].substring(c+1).trim());}
   String target=first[1].split("\\?",2)[0];if(!Objects.equals(h.get("host"),address+":"+server.getLocalPort()))return;
   if(target.equals("/join/"+token)){http(out,200,"OK","text/html;charset=UTF-8",page);return;}
   if((!target.equals("/socket/"+token)&&!target.equals("/native/"+roomCode.value))||!origin().equals(h.get("origin"))||!"websocket".equalsIgnoreCase(h.get("upgrade"))||!"13".equals(h.get("sec-websocket-version"))) {http(out,404,"Not Found","text/plain",new byte[0]);return;}
   String key=h.get("sec-websocket-key");if(key==null||Base64.getDecoder().decode(key).length!=16)return;
   synchronized(this){if(closed||peer!=null){http(out,409,"Conflict","text/plain",new byte[0]);return;}peer=s;attached=true;}
   events.event("lan-request",s.getInetAddress().getHostAddress());if(!approval.await(25,TimeUnit.SECONDS)||!approved||closed){http(out,403,"Forbidden","text/plain",new byte[0]);if(!closed)events.event("lan-error","Bağlantı reddedildi veya onay süresi doldu");return;}
   String accept=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
   out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "+accept+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();s.setSoTimeout(30000);
   Thread writer=new Thread(()->{try{while(!closed&&!s.isClosed()){String m=outgoing.poll(1,TimeUnit.SECONDS);if(m!=null)frame(out,1,m.getBytes(StandardCharsets.UTF_8));}}catch(Exception ignored){try{s.close();}catch(IOException ignored2){}}},"zink-lan-writer");writer.setDaemon(true);writer.start();
   connected=true;events.event("lan-open","");
   ByteArrayOutputStream fragments=null;long window=System.currentTimeMillis();int count=0;
   while(!closed){int b1=in.read(),b2=in.read();if(b1<0||b2<0)break;boolean fin=(b1&128)!=0;int op=b1&15;if((b1&112)!=0||(b2&128)==0)break;long len=b2&127;if(len==126)len=(read(in)<<8)|read(in);else if(len==127){len=0;for(int k=0;k<8;k++){len=(len<<8)|read(in);if(len>262144||len<0)throw new IOException("length");}}if(len>262144||(op>=8&&(!fin||len>125)))break;
    byte[] mask=readBytes(in,4),data=readBytes(in,(int)len);for(int k=0;k<data.length;k++)data[k]^=mask[k&3];
    if(op==8){connected=false;if(data.length!=1)frame(out,8,data);break;}if(op==9){frame(out,10,data);continue;}if(op==10)continue;
    if(op==1&&fragments==null)fragments=new ByteArrayOutputStream();else if(op!=0||fragments==null)break;
    if(fragments.size()+data.length>262144)break;fragments.write(data);
    if(fin){long now=System.currentTimeMillis();if(now-window>=1000){window=now;count=0;}if(++count>180)break;events.event("lan-message",fragments.toString("UTF-8"));fragments=null;}
   }
  }catch(Exception ignored){}finally{clients.remove(s);try{s.close();}catch(IOException ignored){}if(attached){events.event("lan-close","");close();}}
 }
 private static int read(InputStream in)throws IOException{int b=in.read();if(b<0)throw new EOFException();return b;}
 private static byte[] readBytes(InputStream in,int n)throws IOException{byte[] b=new byte[n];int off=0;while(off<n){int r=in.read(b,off,n-off);if(r<0)throw new EOFException();off+=r;}return b;}
 private static void frame(OutputStream out,int op,byte[] b)throws IOException{synchronized(out){out.write(128|op);int n=b.length;if(n<126)out.write(n);else if(n<=65535){out.write(126);out.write(n>>8);out.write(n);}else{out.write(127);for(int k=7;k>=0;k--)out.write((int)(((long)n)>>(8*k))&255);}out.write(b);out.flush();}}
 boolean send(String s){if(closed||!connected||peer==null||s==null||s.length()>262144||s.getBytes(StandardCharsets.UTF_8).length>262144)return false;if(!outgoing.offer(s)){events.event("lan-error","Yerel bağlantı kuyruğu doldu");close();return false;}return true;}
 @Override public synchronized void close(){if(closed)return;closed=true;connected=false;approval.countDown();try{server.close();}catch(IOException ignored){}synchronized(clients){for(Socket s:clients)try{s.close();}catch(IOException ignored){}clients.clear();}pool.shutdownNow();outgoing.clear();}
}


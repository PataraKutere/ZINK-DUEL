package com.zink.duel;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.io.*;
public final class LanRoomSmoke {
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);System.out.println("PASS "+what);}
 static String raw(String base,String path,String origin)throws Exception{
  URI u=URI.create(base);try(Socket s=new Socket(u.getHost(),u.getPort())){
   s.setSoTimeout(4000);
   s.getOutputStream().write(("GET "+path+" HTTP/1.1\r\nHost: "+u.getAuthority()+"\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\nOrigin: "+origin+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
   return new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII)).readLine();
  }
 }
 public static void main(String[] args)throws Exception{
  AtomicReference<LanRoom> ref=new AtomicReference<>();
  BlockingQueue<String> events=new LinkedBlockingQueue<>(),received=new LinkedBlockingQueue<>();
  try(LanRoom room=new LanRoom("<html>offline-test</html>".getBytes(StandardCharsets.UTF_8),(kind,value)->{events.add(kind+":"+value);if(kind.equals("lan-request"))ref.get().approve();},InetAddress.getByName("127.0.0.1"))){
   ref.set(room);room.start();HttpClient client=HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(3)).build();
   var response=client.send(HttpRequest.newBuilder(URI.create(room.url())).GET().build(),HttpResponse.BodyHandlers.ofString());
   check(response.statusCode()==200&&response.body().equals("<html>offline-test</html>"),"offline page served");
   String path="/socket/"+room.serviceToken();
   check(raw(room.origin(),path,"http://wrong.example").contains("404"),"wrong origin rejected");
   check(raw(room.origin(),"/socket/invalid",room.origin()).contains("404"),"wrong token rejected");
   WebSocket ws=client.newWebSocketBuilder().header("Origin",room.origin()).buildAsync(URI.create(room.origin().replace("http:","ws:")+path),new WebSocket.Listener(){
    public void onOpen(WebSocket socket){socket.request(1);}
    public CompletionStage<?> onText(WebSocket socket,CharSequence data,boolean last){received.add(data.toString());socket.request(1);return CompletableFuture.completedFuture(null);}
   }).get(5,TimeUnit.SECONDS);
   check(events.poll(2,TimeUnit.SECONDS).startsWith("lan-url:"),"room event");
   check(events.poll(2,TimeUnit.SECONDS).startsWith("lan-request:"),"explicit approval request");
   check(events.poll(2,TimeUnit.SECONDS).startsWith("lan-open:"),"approved websocket opened");
   ws.sendText("guest-input",true).get(2,TimeUnit.SECONDS);
   check("lan-message:guest-input".equals(events.poll(2,TimeUnit.SECONDS)),"guest to host payload");
   check(room.send("host-state"),"host queued state");
   check("host-state".equals(received.poll(2,TimeUnit.SECONDS)),"host to guest payload");
   check(raw(room.origin(),path,room.origin()).contains("409"),"second peer rejected");
   ws.sendClose(1000,"done").get(2,TimeUnit.SECONDS);
   check("lan-close:".equals(events.poll(3,TimeUnit.SECONDS)),"disconnect event");
  }
  AtomicReference<LanRoom> denied=new AtomicReference<>();
  try(LanRoom room=new LanRoom(new byte[0],(kind,value)->{if(kind.equals("lan-request"))denied.get().reject();},InetAddress.getByName("127.0.0.1"))){
   denied.set(room);room.start();String path="/socket/"+room.serviceToken();
   String result=raw(room.origin(),path,room.origin());check(result==null||!result.contains("101"),"unapproved peer cannot connect");
  }
 }
}
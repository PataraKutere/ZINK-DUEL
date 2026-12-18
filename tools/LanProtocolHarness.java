package com.zink.duel;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Real loopback HTTP/WebSocket transport controlled by the JavaScript protocol test. */
public final class LanProtocolHarness {
 static synchronized void emit(String kind,String value){
  System.out.println(kind+"\t"+Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)));System.out.flush();
 }
 static String decode(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
 public static void main(String[] args)throws Exception{
  byte[] page=Files.readAllBytes(Path.of(args[0]));
  HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  try(LanRoom room=new LanRoom(page,LanProtocolHarness::emit,InetAddress.getByName("127.0.0.1"));
      BufferedReader input=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8))){
   room.start();
   var response=client.send(HttpRequest.newBuilder(URI.create(room.url())).GET().build(),HttpResponse.BodyHandlers.ofByteArray());
   if(response.statusCode()!=200||!Arrays.equals(page,response.body())||!response.headers().firstValue("Content-Security-Policy").orElse("").contains("default-src 'none'"))throw new AssertionError("offline page integrity or CSP");
   emit("page-verified",Integer.toString(page.length));
   final java.util.concurrent.atomic.AtomicReference<LanGuest> guest=new java.util.concurrent.atomic.AtomicReference<>();
   for(String line;(line=input.readLine())!=null;){
    String[] m=line.split("\t",2);
    if(m[0].equals("connect")){
     String c=room.code(),formatted=c.substring(0,3)+"-"+c.substring(3,6)+"-"+c.substring(6);
     LanCode decoded=LanCode.parse(formatted.toLowerCase(Locale.ROOT));
     if(!decoded.address.isLoopbackAddress()||decoded.port!=room.port()||!decoded.value.equals(c))throw new AssertionError("short code round trip");
     LanGuest g=new LanGuest(decoded,(kind,value)->emit(kind.replace("lan-","guest-"),value));guest.set(g);g.start();
    }else if(m[0].equals("approve"))room.approve();
    else if(m[0].equals("host-send")){if(!room.send(decode(m[1])))emit("transport-error","host send rejected");}
    else if(m[0].equals("guest-send")){LanGuest g=guest.get();if(g==null||!g.send(decode(m[1])))emit("transport-error","guest not connected");}
    else if(m[0].equals("guest-close")){LanGuest g=guest.get();if(g!=null)g.close();}
    else if(m[0].equals("stop"))break;
   }
  }
 }
}

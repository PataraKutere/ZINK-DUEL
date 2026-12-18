package com.zink.duel;
import java.net.*;
import java.security.SecureRandom;
import java.util.Locale;

/** Nine base32 symbols: private IPv4, one of four LAN ports, and a room nonce. */
final class LanCode {
 static final int BASE_PORT=37821, PORT_COUNT=4;
 private static final String ALPHABET="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
 private static final int NONCE_BITS=18, NONCE_MASK=(1<<NONCE_BITS)-1;
 private static final int A172=0x1000000,A192=0x1100000,LOOP=0x1110000;
 final String value;final InetAddress address;final int port;
 private LanCode(String value,InetAddress address,int port){this.value=value;this.address=address;this.port=port;}
 static String normalize(String value){return value==null?"":value.trim().toUpperCase(Locale.ROOT).replace("-","").replace(" ","");}
 static LanCode create(InetAddress ip,int port)throws Exception{
  int offset=port-BASE_PORT;if(offset<0||offset>=PORT_COUNT)throw new IllegalArgumentException("port");
  byte[] b=ip.getAddress();if(b.length!=4)throw new IllegalArgumentException("IPv4");
  int a=b[0]&255,c=b[1]&255,d=b[2]&255,e=b[3]&255,index;
  if(a==10)index=(c<<16)|(d<<8)|e;
  else if(a==172&&c>=16&&c<=31)index=A172+((c-16)<<16)+(d<<8)+e;
  else if(a==192&&c==168)index=A192+(d<<8)+e;
  else if(a==127&&c==0&&d==0&&e==1)index=LOOP;
  else throw new IllegalArgumentException("private IPv4 required");
  long bits=((long)index<<20)|((long)offset<<NONCE_BITS)|new SecureRandom().nextInt(NONCE_MASK+1);
  char[] chars=new char[9];for(int i=8;i>=0;i--){chars[i]=ALPHABET.charAt((int)(bits&31));bits>>>=5;}
  return new LanCode(new String(chars),ip,port);
 }
 static LanCode parse(String raw)throws Exception{
  String value=normalize(raw);if(value.length()!=9)throw new IllegalArgumentException("9 character code required");
  long bits=0;for(int i=0;i<9;i++){int n=ALPHABET.indexOf(value.charAt(i));if(n<0)throw new IllegalArgumentException("invalid code");bits=(bits<<5)|n;}
  int index=(int)(bits>>>20),port=BASE_PORT+(int)((bits>>>NONCE_BITS)&3);byte[] b;
  if(index<A172)b=new byte[]{10,(byte)(index>>>16),(byte)(index>>>8),(byte)index};
  else if(index<A192){int n=index-A172;b=new byte[]{(byte)172,(byte)(16+(n>>>16)),(byte)(n>>>8),(byte)n};}
  else if(index<LOOP){int n=index-A192;b=new byte[]{(byte)192,(byte)168,(byte)(n>>>8),(byte)n};}
  else if(index==LOOP)b=new byte[]{127,0,0,1};
  else throw new IllegalArgumentException("invalid private IPv4");
  return new LanCode(value,InetAddress.getByAddress(b),port);
 }
 String origin(){return "http://"+address.getHostAddress()+":"+port;}
}

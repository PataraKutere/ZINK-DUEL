package com.zink.duel;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.Test;
import static org.junit.Assert.*;

public class LanInviteQrTest {
 private static final String TOKEN="ABCDEFGHIJKLMNOPQRSTUVwx";
 @Test public void cameraDecodesExactPrivateInvite()throws Exception{
  for(String host:new String[]{"10.0.0.2","172.31.254.253","192.168.255.254"}){
   String url="http://"+host+":65535/join/"+TOKEN;
   BitMatrix matrix=LanInviteQr.encode(url);
   int w=matrix.getWidth(),h=matrix.getHeight();int[] pixels=new int[w*h];
   for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[y*w+x]=matrix.get(x,y)?0xff000000:0xffffffff;
   for(int i=0;i<w;i++){assertFalse(matrix.get(i,0));assertFalse(matrix.get(i,h-1));}
   assertEquals(url,new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,pixels)))).getText());
  }
 }
 @Test public void rejectsNonLocalOrMalformedLinks(){
  for(String s:new String[]{"https://192.168.1.2:1234/join/"+TOKEN,"http://8.8.8.8:1234/join/"+TOKEN,"http://172.32.1.2:1234/join/"+TOKEN,"http://192.168.1.2:1234/join/"+TOKEN+"?x=1","http://192.168.1.2:1234/join/short","http://example.com:1234/join/"+TOKEN})assertFalse(s,LanInviteQr.valid(s));
 }
}

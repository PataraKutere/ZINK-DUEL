package com.zink.duel;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.net.URI;
import java.util.EnumMap;
import java.util.Map;

/** Generates the invite locally; no remote QR provider or device/account data. */
final class LanInviteQr {
 private LanInviteQr(){}
 static boolean valid(String value){
  if(value==null||value.length()>90)return false;
  try{
   URI u=URI.create(value);String h=u.getHost();
   if(!"http".equals(u.getScheme())||h==null||u.getPort()<1||u.getPort()>65535||u.getUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null||!u.getRawPath().matches("/join/[A-Za-z0-9_-]{24}"))return false;
   String[] fields=h.split("\\.",-1);if(fields.length!=4)return false;
   int[] a=new int[4];for(int i=0;i<4;i++){if(!fields[i].matches("0|[1-9][0-9]{0,2}"))return false;a[i]=Integer.parseInt(fields[i]);if(a[i]>255)return false;}
   return a[0]==10||a[0]==172&&a[1]>=16&&a[1]<=31||a[0]==192&&a[1]==168;
  }catch(RuntimeException e){return false;}
 }
 static BitMatrix encode(String value)throws WriterException{
  if(!valid(value))throw new IllegalArgumentException("Not a local room invite");
  Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
  hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);
  hints.put(EncodeHintType.MARGIN,4);
  hints.put(EncodeHintType.CHARACTER_SET,"UTF-8");
  return new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,256,256,hints);
 }
}

package com.zink.duel;
import java.io.*;
import java.util.*;
/** Geometry-only OBJ loader. Supports polygon triangulation and relative indices. */
public final class NativeObjMesh {
 private NativeObjMesh(){}
 public static float[] read(Reader source) throws IOException {
  BufferedReader in=new BufferedReader(source);
  List<float[]> points=new ArrayList<>();List<Float> triangles=new ArrayList<>();
  String line;int lines=0;
  while((line=in.readLine())!=null){
   if(++lines>500000||line.length()>65536)throw new IOException("OBJ limit");
   int comment=line.indexOf('#');if(comment>=0)line=line.substring(0,comment);
   String[] t=line.trim().split("\\s+");
   try{
    if(t[0].equals("v")){if(t.length<4||points.size()>=100000)throw new IOException("OBJ vertex limit");float[] p={Float.parseFloat(t[1]),Float.parseFloat(t[2]),Float.parseFloat(t[3])};for(float v:p)if(!Float.isFinite(v))throw new IOException("Nonfinite vertex");points.add(p);}
    else if(t[0].equals("f")){if(t.length<4||t.length>1025)throw new IOException("Invalid face");int first=index(t[1],points.size()),prev=index(t[2],points.size());for(int j=3;j<t.length;j++){int next=index(t[j],points.size());if(triangles.size()>2700000-9)throw new IOException("OBJ triangle limit");for(int k:new int[]{first,prev,next})for(float v:points.get(k))triangles.add(v);prev=next;}}
   }catch(NumberFormatException e){throw new IOException("Invalid OBJ number at "+lines,e);}
  }
  if(triangles.isEmpty())throw new IOException("Empty mesh");
  float[] out=new float[triangles.size()];for(int i=0;i<out.length;i++)out[i]=triangles.get(i);return out;
 }
 private static int index(String token,int size)throws IOException{int raw=Integer.parseInt(token.split("/",-1)[0]);int i=raw>0?raw-1:size+raw;if(raw==0||i<0||i>=size)throw new IOException("Invalid OBJ index");return i;}
}

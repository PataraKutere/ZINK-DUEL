package com.zink.duel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/** Geometry and collision from the bundled web REDLINE layout. Offline walkthrough only. */
final class NativeRedline {
    static final int W=25,H=17;
    static final float ORIGIN_X=12.5f,ORIGIN_Y=8.5f,EYE=1.44f;
    static final float SPAWN_X=3.5f-ORIGIN_X,SPAWN_Z=8.5f-ORIGIN_Y;
    static final float YAW=(float)(Math.PI/2);
    final String[] rows;
    private NativeRedline(String[] rows){this.rows=rows;}

    static NativeRedline read(Reader source) throws IOException {
        BufferedReader input=new BufferedReader(source);
        String[] rows=new String[H];
        for(int y=0;y<H;y++){
            String row=input.readLine();
            if(row==null||row.length()!=W)throw new IOException("REDLINE dimensions");
            for(int x=0;x<W;x++){
                char c=row.charAt(x);
                if(".#rcg".indexOf(c)<0||((x==0||y==0||x==W-1||y==H-1)&&c!='#'))
                    throw new IOException("Invalid REDLINE tile");
            }
            rows[y]=row;
        }
        if(input.readLine()!=null)throw new IOException("Unexpected REDLINE rows");
        NativeRedline map=new NativeRedline(rows);
        if(map.blocked(SPAWN_X,SPAWN_Z))throw new IOException("Blocked REDLINE spawn");
        return map;
    }

    char tile(int x,int y){return x<0||y<0||x>=W||y>=H?'#':rows[y].charAt(x);}

    boolean blocked(float x,float z){
        if(!Float.isFinite(x)||!Float.isFinite(z))return true;
        float px=x+ORIGIN_X,py=z+ORIGIN_Y;
        int l=(int)Math.floor(px-.22f),r=(int)Math.floor(px+.22f);
        int t=(int)Math.floor(py-.22f),b=(int)Math.floor(py+.22f);
        return tile(l,t)!='.'||tile(r,t)!='.'||tile(l,b)!='.'||tile(r,b)!='.';
    }

    private static float clamp(float t){return Math.max(0,Math.min(1,t));}
    private static float ground(float x,float y){
        return .95f*clamp((Math.abs(y-8.5f)-4.2f)/1.9f)*clamp((8.5f-Math.abs(x-12.5f))/3f);
    }
    static float floor(float x,float z){
        float gx=(x+ORIGIN_X)*2,gz=(z+ORIGIN_Y)*2;
        int ix=(int)Math.floor(gx),iz=(int)Math.floor(gz);
        float u=gx-ix,v=gz-iz,a=ground(ix*.5f,iz*.5f),b=ground((ix+1)*.5f,iz*.5f);
        float c=ground((ix+1)*.5f,(iz+1)*.5f),d=ground(ix*.5f,(iz+1)*.5f);
        return u>=v?a+(b-a)*u+(c-b)*v:a+(c-d)*u+(d-a)*v;
    }

    static float height(char tile){
        switch(tile){case '#':return 5.4f;case 'r':return 2.15f;case 'g':return 1.65f;case 'c':return 1.05f;default:return 0;}
    }

    Geometry[] geometry(){
        Builder floor=new Builder(.35f,.39f,.43f), shell=new Builder(.28f,.31f,.36f);
        Builder red=new Builder(.67f,.12f,.13f), crate=new Builder(.48f,.34f,.22f), cover=new Builder(.28f,.42f,.32f);
        for(int z=0;z<H*2;z++)for(int x=0;x<W*2;x++){
            if(tile(x/2,z/2)!='.')continue;
            float a=x*.5f,b=z*.5f;
            floor.quad(point(a,b,ground(a,b)),point(a+.5f,b,ground(a+.5f,b)),point(a+.5f,b+.5f,ground(a+.5f,b+.5f)),point(a,b+.5f,ground(a,b+.5f)));
        }
        shell.quad(point(1,1,5.4f),point(W-1,1,5.4f),point(W-1,H-1,5.4f),point(1,H-1,5.4f));
        for(int z=0;z<H;z++)for(int x=0;x<W;x++){
            char c=tile(x,z);
            if(c=='.')continue;
            Builder g=c=='#'?shell:c=='r'?red:c=='c'?crate:cover;
            float y=-.05f,top=c=='#'?5.4f:ground(x+.5f,z+.5f)+height(c);
            float[] a=point(x,z,y),b=point(x+1,z,y),d=point(x,z+1,y),e=point(x+1,z+1,y);
            float[] A=point(x,z,top),B=point(x+1,z,top),D=point(x,z+1,top),E=point(x+1,z+1,top);
            if(tile(x,z-1)!='#')g.quad(a,b,B,A);
            if(tile(x+1,z)!='#')g.quad(b,e,E,B);
            if(tile(x,z+1)!='#')g.quad(e,d,D,E);
            if(tile(x-1,z)!='#')g.quad(d,a,A,D);
            if(c!='#')g.quad(A,B,E,D);
        }
        return new Geometry[]{floor.finish(),shell.finish(),red.finish(),crate.finish(),cover.finish()};
    }
    private static float[] point(float x,float y,float h){return new float[]{x-ORIGIN_X,h,y-ORIGIN_Y};}
    static final class Geometry {
        final float[] vertices,color;
        Geometry(float[] vertices,float[] color){this.vertices=vertices;this.color=color;}
    }
    private static final class Builder {
        final List<float[]> points=new ArrayList<>();
        final float[] color;
        Builder(float r,float g,float b){color=new float[]{r,g,b};}
        void quad(float[] a,float[] b,float[] c,float[] d){
            points.add(a);points.add(b);points.add(c);points.add(a);points.add(c);points.add(d);
        }
        Geometry finish(){
            float[] out=new float[points.size()*3];int i=0;
            for(float[] point:points)for(float number:point)out[i++]=number;
            return new Geometry(out,color);
        }
    }
}

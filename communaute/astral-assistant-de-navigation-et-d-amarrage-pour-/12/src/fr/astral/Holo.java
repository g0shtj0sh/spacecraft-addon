package fr.astral;
import java.util.*;
final class Holo {
    static final int W=320,H=240;
    final int[] pixels=new int[W*H];
    record Cell(double x,double y,double z,boolean port){}
    final List<Cell> points=new ArrayList<>();
    double radius=1;
    void add(double x,double y,double z,boolean port){
        points.add(new Cell(x,y,z,port));
        radius=Math.max(radius,Math.sqrt(x*x+y*y+z*z)+.8);
    }
    static int light(int rgb,double amount){
        int r=(int)((rgb>>16&255)*amount),g=(int)((rgb>>8&255)*amount),b=(int)((rgb&255)*amount);
        return 0xff000000|Math.min(255,r)<<16|Math.min(255,g)<<8|Math.min(255,b);
    }
    void face(double x,double y,double ax,double ay,double bx,double by,int color,int edge){
        double det=ax*by-ay*bx;
        if(Math.abs(det)<.01)return;
        double dx=(Math.abs(ax)+Math.abs(bx))*.5,dy=(Math.abs(ay)+Math.abs(by))*.5;
        for(int j=Math.max(0,(int)(y-dy));j<=Math.min(H-1,y+dy);j++)
            for(int i=Math.max(0,(int)(x-dx));i<=Math.min(W-1,x+dx);i++){
                double u=Math.abs(((i-x)*by-(j-y)*bx)/det),v=Math.abs(((j-y)*ax-(i-x)*ay)/det);
                if(u<=.501 && v<=.501)pixels[j*W+i]=Math.max(u,v)>.45?edge:color;
            }
    }
    static double[] project(Cell p,double angle,double zoom,double radius){
        double c=Math.cos(angle),s=Math.sin(angle),k=zoom*108/radius;
        return new double[]{W/2.+k*(p.x*c-p.z*s),H/2.+k*(.42*(p.x*s+p.z*c)-p.y*Math.sqrt(1-.42*.42))};
    }
    void draw(double angle,double zoom,int tint){
        for(int j=0;j<H;j++)for(int i=0;i<W;i++){
            int dx=i-W/2,dy=j-H/2;
            boolean line=j>146 && ((i+(j-146)*2)%46==0 || (i-(j-146)*2)%46==0);
            double shade=.62+Math.max(0,1-(dx*dx+dy*dy)/28000.)*.37;
            pixels[j*W+i]=light(line?0x394857:0x273342,shade);
        }
        double c=Math.cos(angle),s=Math.sin(angle),k=zoom*108/radius;
        double tilt=.42,up=Math.sqrt(1-tilt*tilt);
        points.sort(Comparator.comparingDouble(p->(s*p.x+c*p.z)*up+p.y*tilt));
        double ax=k*c,ay=k*tilt*s,bx=-k*s,by=k*tilt*c,cy=-k*up;
        for(var p:points){
            double x=W/2.+p.x*ax+p.z*bx,y=H/2.+p.x*ay+p.z*by+p.y*cy;
            int base=p.port?0xffb327:tint;
            int edge=light(base,1.42);
            if(k<1.6){
                if(x>=0&&x<W&&y>=0&&y<H)pixels[(int)y*W+(int)x]=edge;
                continue;
            }
            face(x+Math.signum(s)*ax*.5,y+Math.signum(s)*ay*.5,bx,by,0,cy,light(base,.52),edge);
            face(x+Math.signum(c)*bx*.5,y+Math.signum(c)*by*.5,ax,ay,0,cy,light(base,.71),edge);
            face(x,y+cy*.5,ax,ay,bx,by,light(base,1.02),edge);
        }
        for(int j=0;j<H;j+=4)for(int i=0;i<W;i++)pixels[j*W+i]=light(pixels[j*W+i],.91);
    }
}

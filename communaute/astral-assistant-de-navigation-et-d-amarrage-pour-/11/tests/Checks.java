package fr.astral;
import org.joml.Vector3d;
public class Checks {
    static int n;
    static void check(boolean ok){if(!ok)throw new AssertionError(n+1);n++;}
    public static void main(String[] args){
        check(Flight.inRange(14.999));check(!Flight.inRange(15));check(!Flight.inRange(15.001));
        var zero=new Vector3d();var x=new Vector3d(1,0,0);
        check(Flight.guide(zero,zero,5).length()==0);
        check(Flight.guide(x,new Vector3d(3,0,0),5).length()==0);
        check(Flight.guide(new Vector3d(100,0,0),zero,5).equals(x));
        check(Flight.approach(new Vector3d(-4,1,0),x).equals(new Vector3d(0,1,0)));
        check(Flight.approach(new Vector3d(-4,0,0),x).x<0);
        check(Flight.approach(new Vector3d(-.5,2,0),x).x>0);
        try{ Flight.approach(x,x); throw new AssertionError(); }catch(IllegalArgumentException ex){n++;}
        check(Order.parse("vie propulsion defense utilitaires industrie charge").get(1).equals("propulsion"));
        for(String bad:new String[]{"vie","vie vie defense utilitaires industrie charge","vie propulsion defense utilitaires industrie inconnu"}){
            try{Order.parse(bad);throw new AssertionError();}catch(IllegalArgumentException ex){n++;}
        }
        var dest=new Vector3d(100,1000,100);
        for(Vector3d start:new Vector3d[]{new Vector3d(0,64,0), new Vector3d(150,70,80),new Vector3d(100,64,100),new Vector3d(100,300,-25)}){
            var gap=new Vector3d(dest).sub(start);
            var cmd=Flight.travel(gap,zero);
            System.out.printf("from %.0f %.0f %.0f => %.2f %.2f %.2f%n",start.x,start.y,start.z,cmd.x,cmd.y,cmd.z);
            check(cmd.x==Math.signum(gap.x) && cmd.y==1 && cmd.z==Math.signum(gap.z));
        }
        check(Flight.travel(dest,new Vector3d(0,8,0)).equals(new Vector3d(1,0,1)));
        check(Flight.travel(dest,new Vector3d(5,0,0)).equals(new Vector3d(0,1,1)));
        check(Flight.travel(zero,zero).length()==0);
        check(Flight.stalled(100,100));check(!Flight.stalled(100,90));check(!Flight.stalled(0,0));
        check(Flight.angle(x,new Vector3d(-1,0,0))==0);
        check(Flight.angle(x,x)==180);
        check(Flight.angle(x,new Vector3d(0,1,0))==90);
        check(Flight.angle(x,new Vector3d(-1,0,0).rotateY(Math.toRadians(1.9)))<2);
        check(Flight.angle(x,new Vector3d(-1,0,0).rotateY(Math.toRadians(2.1)))>2);
        for(Vector3d normal:new Vector3d[]{x,new Vector3d(0,1,0),new Vector3d(0,0,1),new Vector3d(-1,0,0),new Vector3d(0,-1,0),new Vector3d(0,0,-1)}){
            Vector3d gap=new Vector3d(normal).mul(-8);
            Vector3d push=Flight.guide(Flight.approach(gap,normal),zero,.45);
            check(push.dot(normal)<-.4);
            var side=new Vector3d(normal.y,normal.z,normal.x);
            var move=Flight.guide(Flight.approach(gap.add(side),normal),zero,.45);
            check(move.dot(side)>.4 && Math.abs(move.dot(normal))<1e-6);
        }
        check(!Flight.sameAssembly(7,-1,8,-1));
        check(Flight.sameAssembly(7,-1,7,-1));
        check(Flight.sameAssembly(7,3,8,3));
        check(Flight.sameAssembly(7,-1,8,7));
        check(Flight.sameAssembly(8,7,7,-1));
        check(!Flight.sameAssembly(7,3,8,4));
        check(!Flight.sameAssembly(7,-1,8,4));
        check(Flight.braking(1.51,false));check(Flight.braking(.6,false));
        check(Flight.braking(.22,true));check(!Flight.braking(.12,true));
        check(!Flight.braking(.32,false));check(Flight.braking(Double.NaN,false));
        check(Flight.withinCorridor(x,x,1));check(!Flight.withinCorridor(new Vector3d(1,1,0),x,1));
        check(!Flight.withinCorridor(new Vector3d(-1,0,0),x,1));
        check(!Flight.withinCorridor(new Vector3d(2,0,0),x,1));
        check(Math.abs(Flight.staging(new Vector3d(-6.01,0,0),x,1).x+4.91)<.00001);
        for(var normal:new Vector3d[]{x,new Vector3d(-1,0,0),new Vector3d(0,1,0),new Vector3d(0,0,-1)}){
            check(Flight.staging(new Vector3d(normal).mul(-1.1),normal,1).length()<.001);
            check(Flight.staging(new Vector3d(normal).mul(-5),normal,1).dot(normal)<0);
            check(Flight.staging(new Vector3d(normal).mul(-.2),normal,1).dot(normal)>0);
        }
        var pair=Flight.plan(6.01,5,5);
        check(pair.own()==2.95 && pair.other()==2.96 && pair.approach()<1e-8);
        check(Flight.plan(6.01,0,10).other()==5.91);
        check(Flight.plan(6.01,1,7).other()==4.91);
        check(Math.abs(Flight.plan(6.01,1,2).approach()-2.91)<1e-8);
        check(Flight.plan(.08,1,1).stroke()==0);
        check(Flight.axialGap(new Vector3d(-6.01,3,7),x)==6.01);
        check(Flight.axialGap(new Vector3d(3,0,0),x)==0);
        for(int i=0;i<1500;i++){
            double gap=i*.01,a=(i%59)*.10,b=(i%47)*.10;
            var plan=Flight.plan(gap,a,b);
            check(plan.own()>=0 && plan.own()<=a+1e-8 && plan.other()>=0 && plan.other()<=b+1e-8);
            check(Math.abs(plan.stroke()+plan.approach()-Math.max(0,gap-.10))<1e-8);
        }
        check(Flight.choose(6.01,new double[]{1,2,3,4})==3);
        check(Flight.choose(1.95,new double[]{3,1,2})==1);
        check(Flight.ready(.6,.05,2.1,2.1,.01));
        check(!Flight.ready(8,.05,2.1,2.1,.01));
        check(!Flight.ready(.6,.5,2.1,2.1,.01));
        check(!Flight.ready(.6,.05,2.1,2.1,.3));
        check(!Flight.ready(.6,.05,1.1,2.1,.01));
        for(var face:new Vector3d[]{x,new Vector3d(0,1,0),new Vector3d(0,0,1),new Vector3d(-1,0,0),new Vector3d(0,-1,0),new Vector3d(0,0,-1)}){
            for(var target:new Vector3d[]{x,new Vector3d(0,1,0),new Vector3d(0,0,1),new Vector3d(-1,0,0),new Vector3d(0,-1,0),new Vector3d(0,0,-1)}){
                var current=new Vector3d(face);
                for(int t=0;t<200;t++){
                    var command=Flight.turn(current,target);
                    if(command.length()<1e-8)break;
                    double a=command.length()*.1;
                    command.normalize();
                    current.rotateAxis(a,command.x,command.y,command.z);
                }
                check(Flight.angle(current,target)<.7);
            }
        }
        Vector3d ahead=new Vector3d(24,0,0);
        check(Flight.next(ahead,(a,b)->true)==ahead);
        check(Flight.next(ahead,(a,b)->false)==null);
        Flight.Clear wall=(a,b)->{
            for(int j=0;j<=100;j++){
                var test=new Vector3d(a).lerp(b,j*.01);
                if(test.x>=7 && test.x<=13 && Math.abs(test.y)<=3 && Math.abs(test.z)<=3)return false;
            }
            return true;
        };
        var via=Flight.next(ahead,wall);
        check(via!=null && via!=ahead && wall.test(zero,via));
        check(Flight.next(ahead,(a,b)->wall.test(a,b)&&b.y<=0)!=null);
        Holo h=new Holo();
        for(int i=-4;i<=4;i++)for(int j=-1;j<=1;j++)h.add(i,0,j,i==4);
        h.draw(0,1,0xff42c8fa);
        int[] first=h.pixels.clone();
        h.draw(.62,1,0xff42c8fa);
        check(!java.util.Arrays.equals(first,h.pixels));
        check(java.util.Arrays.stream(h.pixels).anyMatch(p->(p>>16&255)>200));
        for(int i=0;i<36;i++){
            h.draw(i*Math.PI/18,i%2==0?.6:1.8,0xff42c8fa);
            check(java.util.Arrays.stream(h.pixels).allMatch(p->p>>>24==255));
        }
        check(Flight.ready(0,.35,2.1,2.1,.05));
        check(!Flight.ready(0,.35,2.35,2.1,.05));
        check(!Flight.ready(0,.01,1.98,2.1,.05));
        check(!Flight.ready(1.2,.30,10.1,10.1,.05));
        check(Flight.settle(.40,1));check(!Flight.settle(.41,1));
        check(!Flight.settle(.32,11));check(Flight.settle(.13,30));
        check(Flight.center(new Vector3d(-4,.27,0),x,.30).y==0);
        check(Flight.center(new Vector3d(0,.41,0),x,.30).x==0);
        check(Flight.center(new Vector3d(0,.41,0),x,.30).y>0);
        check(Flight.dockCap(5)>.32 && Flight.dockCap(5)<.55);
        for(double length:new double[]{.5,2,6,10})for(int off=0;off<=50;off++)
            for(int depth=0;depth<=50;depth++){
                double lat=off*.01, along=depth*.01;
                if(Flight.ready(1,lat,length+along,length+.1,.05))
                    check(Math.hypot(lat+length*Math.sin(Math.toRadians(1)),along+length*(1-Math.cos(Math.toRadians(1))))<.5);
            }
        for(int i=0;i<36;i++){
            double angle=i*Math.PI/18;
            double[] pixel=Holo.project(new Holo.Cell(0,0,0,true),angle,1,5);
            check(pixel[0]==160 && pixel[1]==120);
            var point=new Holo.Cell(2,-1,1,true);
            var near=Holo.project(point,angle,.75,5);
            var far=Holo.project(point,angle,1.5,5);
            check(Math.abs((far[0]-160)-2*(near[0]-160))<1e-8);
            check(Math.abs((far[1]-120)-2*(near[1]-120))<1e-8);
        }
        var originalKey=new Release.Key(0,3,21,"Port gauche");
        check(Release.same(originalKey,new Release.Key(0,3,21,"Port gauche")));
        check(!Release.same(originalKey,new Release.Key(1,3,21,"Port gauche")));
        check(!Release.same(originalKey,new Release.Key(0,2,21,"Port gauche")));
        check(!Release.same(originalKey,new Release.Key(0,3,22,"Port gauche")));
        check(!Release.same(originalKey,null));
        System.out.println(n+" checks OK");
    }
}

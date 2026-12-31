package fr.astral;
import org.joml.Vector3d;
import org.joml.Vector3dc;
public final class Flight {
    // Smallest rotation mapping the two port normals to opposite directions.
    static Vector3d turn(Vector3dc from,Vector3dc normal){
        Vector3d dest=new Vector3d(normal).negate();
        Vector3d axis=new Vector3d(from).cross(dest);
        double angle=Math.atan2(axis.length(),from.dot(dest));
        if(angle<Math.toRadians(.65))return new Vector3d();
        if(axis.lengthSquared()<1e-12)axis.set(from).cross(Math.abs(from.y())<.8?new Vector3d(0,1,0):new Vector3d(1,0,0));
        return axis.normalize(Math.min(.32,angle*.85));
    }
    static double choose(double gap,double[] options){
        double best=Double.NaN;
        for(double d:options)if(d>=.25 && d<=5 &&
            (!Double.isFinite(best) || Math.abs(gap-(2*d+.1))<Math.abs(gap-(2*best+.1))))best=d;
        return best;
    }
    // SpaceCraft 0.4.1 tests the Euclidean distance between the two face centers.
    static final double CAPTURE=.50, AIM=.40;
    static boolean positioned(double degrees,double lateral,double gap,double expected){
        double stroke=Math.max(0,expected-.1);
        // Keep space for the projected obliquity of a piston at full travel.
        double side=Math.abs(lateral)+stroke*Math.sin(Math.toRadians(Math.abs(degrees)));
        double residual=gap-stroke;
        return Math.abs(degrees)<=1.3 && residual>=.015 && Math.hypot(side,residual)<=AIM;
    }
    static boolean ready(double degrees,double lateral,double gap,double expected,double speed){
        return positioned(degrees,lateral,gap,expected) && speed<.10;
    }
    static double lateral(Vector3dc gap,Vector3dc normal){
        return new Vector3d(gap).fma(-gap.dot(normal),normal).length();
    }
    static boolean settle(double distance,int delay){
        return distance<=AIM && (delay<=10 || distance<=.14);
    }
    static Vector3d center(Vector3dc error,Vector3dc normal,double maxSide){
        double forward=error.dot(normal);
        Vector3d side=new Vector3d(error).fma(-forward,normal);
        if(side.length()<=maxSide && Math.abs(forward)>.06)return new Vector3d(normal).mul(forward);
        if(forward>.10)return new Vector3d(error);
        // Correct small offsets in place. Leave room to slide for larger offsets.
        if(side.length()>.5)return side.fma(Math.max(0,forward+.50),normal);
        return new Vector3d(error);
    }
    static double dockCap(double d){return d>2?.48:d>.7?.39:.30;}
    interface Clear {boolean test(Vector3d start,Vector3d end);}
    // All points relative to the current center of mass.
    static Vector3d next(Vector3d goal,Clear clear){
        var zero=new Vector3d();
        if(clear.test(zero,goal))return goal;
        if(goal.length()<1)return null;
        var ahead=new Vector3d(goal).normalize();
        var side=new Vector3d(ahead).cross(Math.abs(ahead.y())<.9?new Vector3d(0,1,0):new Vector3d(1,0,0)).normalize();
        var up=new Vector3d(side).cross(ahead);
        for(double width:new double[]{4,9,16,24,32}){
            for(var dir:new Vector3d[]{up,side,new Vector3d(side).negate(),new Vector3d(up).negate()}){
                var offset=new Vector3d(dir).mul(width);
                var pass=new Vector3d(offset).add(goal);
                if(!clear.test(zero,offset) || !clear.test(offset,pass))continue;
                if(clear.test(zero,pass))return pass;
                return offset;
            }
        }
        return null;
    }
    record Plan(double own,double other,double approach) {
        double stroke(){return own+other;}
    }
    static double axialGap(Vector3dc delta,Vector3dc normal){
        return Math.max(0,-delta.dot(normal));
    }
    static Plan plan(double gap,double ownCapacity,double otherCapacity){
        if(!Double.isFinite(gap)|| !Double.isFinite(ownCapacity) || !Double.isFinite(otherCapacity)
            || ownCapacity<0 || otherCapacity<0)throw new IllegalArgumentException();
        // Keep 10 cm clearance. Round down so displayed targets never overshoot.
        double need=Math.max(0,gap-.10);
        long cm=(long)Math.floor(need*100+1e-8);
        long a=(long)Math.floor(ownCapacity*100+1e-8),b=(long)Math.floor(otherCapacity*100+1e-8);
        long total=Math.min(cm,a+b);
        long own=Math.min(a,Math.max(total/2,total-b));
        return new Plan(own/100.,(total-own)/100.,Math.max(0,need-total/100.));
    }
    static boolean braking(double speed,boolean active){
        return !Double.isFinite(speed) || speed>(active?.12:.55);
    }
    static boolean withinCorridor(Vector3dc shift,Vector3dc normal,double travel){
        double extension=shift.dot(normal);
        return extension>=-.08 && extension<=travel+.15 &&
            new Vector3d(shift).fma(-extension,normal).length()<.09;
    }
    static Vector3d staging(Vector3dc delta,Vector3dc normal,double length){return new Vector3d(delta).fma(length+.10,normal);}
    static boolean sameAssembly(int main,int frame,int other,int otherFrame){
        return main==other || (frame>=0 && frame==otherFrame) ||
            (otherFrame>=0 && otherFrame==main) || (frame>=0 && frame==other);
    }
    static double angle(Vector3dc own,Vector3dc target){return Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,-own.dot(target)))));}
    public static boolean inRange(double distance) { return distance>=0 && distance<15; }
    // Cruise independently on each world axis. Zero input delegates braking to dampeners.
    static double cruise(double delta,double speed){
        double distance=Math.abs(delta);
        if(distance<.22)return 0;
        double target=Math.min(4,Math.min(distance*.7,Math.sqrt(1.6*distance)));
        double remaining=target-Math.signum(delta)*speed;
        return Math.signum(delta)*Math.max(0,Math.min(1,remaining));
    }
    public static Vector3d travel(Vector3dc error,Vector3dc velocity){
        if(!error.isFinite() || !velocity.isFinite())return new Vector3d();
        return new Vector3d(cruise(error.x(),velocity.x()),cruise(error.y(),velocity.y()),cruise(error.z(),velocity.z()));
    }
    static boolean stalled(double before,double now){
        return now>2 && now>=before-.25;
    }
    // Demand a velocity that falls with remaining distance. Dampeners handle overspeed.
    public static Vector3d guide(Vector3dc error, Vector3dc velocity, double cap) {
        double d=error.length();
        if (!Double.isFinite(d) || !velocity.isFinite() || d<0.035) return new Vector3d();
        Vector3d desired=new Vector3d(error).mul(Math.min(cap, Math.min(d*.55,Math.sqrt(d*1.6)))/d);
        if(velocity.dot(desired)>desired.lengthSquared()) return new Vector3d();
        Vector3d thrust=desired.sub(velocity);
        return thrust.mul(1/Math.max(1,thrust.length()));
    }
    public static Vector3d approach(Vector3dc delta,Vector3dc normal) {
        double along=delta.dot(normal);
        Vector3d side=new Vector3d(delta).fma(-along,normal);
        if(along>0.1) throw new IllegalArgumentException("Approche par l’arrière");
        if(side.length()>.12) return side.fma(Math.max(0,along+1.5),normal);
        return new Vector3d(delta);
    }
}

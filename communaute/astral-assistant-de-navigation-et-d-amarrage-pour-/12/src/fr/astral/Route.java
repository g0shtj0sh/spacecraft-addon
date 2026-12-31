package fr.astral;
import com.spacecraft.ship.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import java.util.ArrayList;
final class Route {
    final ShipEntity pilot;
    AABB body;
    static boolean showTrail=false;
    static String reason="Aucun contrôle effectué";
    record Obstacle(ShipEntity ship,AABB bounds,Vector3d shift){}
    final ArrayList<Obstacle> others=new ArrayList<>();
    final java.util.HashMap<ShipEntity,ArrayList<AABB>> hulls=new java.util.HashMap<>();
    int inspected;
    Route(ShipEntity h){
        pilot=h;body=h.getWorldBounds();
        for(var g:ShipManager.get(h.level()).ships()){
            if(g==h || g.isRemoved() || g.getStorage().isEmpty())continue;
            if(Helm.aboard(h,g))body=body.minmax(g.getWorldBounds());
            else{
                var d=new Vector3d(g.getVelocity()).mul(2);
                others.add(new Obstacle(g,g.getWorldBounds().expandTowards(d.x,d.y,d.z).inflate(.5),d));
            }
        }
    }
    boolean hit(Obstacle o,AABB box){
        if(!o.bounds.intersects(box))return false;
        // Narrow phase: test occupied cells, not the empty envelope of a grid.
        if(o.ship.getStorage().blockCount()>60000)return true;
        var cells=hulls.computeIfAbsent(o.ship,h->{
            ArrayList<AABB> result=new ArrayList<>();
            var transform=h.getTransform();var d=o.shift;
            h.getStorage().forEachBlock((x,y,z,s)->{
                if(!s.isAir())result.add(transform.toWorldAabb(x,y,z,x+1,y+1,z+1)
                  .expandTowards(d.x,d.y,d.z).inflate(.25));
            });
            return result;
        });
        for(var b:cells)if(b.intersects(box))return true;
        return false;
    }
    boolean refuse(String why){reason=why;return false;}
    boolean open(AABB box){
        var level=Minecraft.getInstance().level;
        for(var obs:others)if(hit(obs,box))return refuse("Vaisseau n° "+obs.ship.getId());
        int x0=(int)Math.floor(box.minX)>>4,x1=(int)Math.floor(box.maxX)>>4;
        int z0=(int)Math.floor(box.minZ)>>4,z1=(int)Math.floor(box.maxZ)>>4;
        if(x1-x0>16 || z1-z0>16)return refuse("Volume de contrôle trop grand");
        int y0=Math.max(level.getMinSectionY(),(int)Math.floor(box.minY)>>4);
        int y1=Math.min(level.getMaxSectionY(),(int)Math.floor(box.maxY)>>4);
        var pos=new net.minecraft.core.BlockPos.MutableBlockPos();
        for(int i=x0;i<=x1;i++)for(int j=z0;j<=z1;j++){
            var chunk=level.getChunkSource().getChunk(i,j,ChunkStatus.FULL,false);
            if(chunk==null)return refuse("Zone non chargée");
            for(int k=y0;k<=y1;k++){
                var section=chunk.getSection(level.getSectionIndexFromSectionY(k));
                if(section.hasOnlyAir())continue;
                int maxX=Math.min(16*i+15,(int)Math.floor(box.maxX));
                int maxY=Math.min(16*k+15,(int)Math.floor(box.maxY));
                int maxZ=Math.min(16*j+15,(int)Math.floor(box.maxZ));
                for(int x=Math.max(16*i,(int)Math.floor(box.minX));x<=maxX;x++)
                for(int z=Math.max(16*j,(int)Math.floor(box.minZ));z<=maxZ;z++)
                for(int y=Math.max(16*k,(int)Math.floor(box.minY));y<=maxY;y++){
                    if(++inspected>1200000)return refuse("Limite de calcul atteinte");
                    var state=section.getBlockState(x&15,y&15,z&15);
                    if(state.isAir())continue;
                    pos.set(x,y,z);
                    var shape=state.getCollisionShape(level,pos);
                    if(shape.isEmpty())continue;
                    for(var b:shape.toAabbs())if(b.move(x,y,z).intersects(box))
                        return refuse(state.getBlock().getName().getString()+" • "+pos.toShortString());
                }
            }
        }
        return true;
    }
    boolean clear(Vector3d start,Vector3d end){
        var delta=new Vector3d(end).sub(start);
        int count=Math.max(1,(int)Math.ceil(delta.length()/3));
        delta.div(count);
        // Do not inflate into the launch pad when departing vertically.
        var b=body.move(start.x,start.y,start.z).expandTowards(delta.x,delta.y,delta.z)
            .expandTowards(Math.signum(delta.x)*.20,Math.signum(delta.y)*.20,Math.signum(delta.z)*.20);
        for(int i=0;i<count;i++){
            if(!open(b))return false;
            b=b.move(delta.x,delta.y,delta.z);
        }
        return true;
    }
    static Vector3d horizon(Vector3dc gap,double speed){
        double ahead=Math.min(48,Math.max(24,12+speed*speed*.65));
        var e=new Vector3d(gap);
        if(e.length()>ahead)e.normalize(ahead);
        return e;
    }
    static void draw(Vector3dc origin,Vector3dc leg,boolean bend){
        if(!showTrail)return;
        var level=Minecraft.getInstance().level;
        for(double d=1;d<=leg.length();d+=1.25){
            var p=new Vector3d(origin).fma(d/leg.length(),leg);
            level.addAlwaysVisibleParticle(bend?ParticleTypes.FLAME:ParticleTypes.END_ROD,p.x,p.y,p.z,0,0,0);
        }
    }
    static ShipEntity viewer;
    static Vector3d previewStart,previewLeg;
    static int previewTicks;
    static boolean previewBend;
    static void preview(ShipEntity h,Vector3d target){
        reset();
        var map=new Route(h);
        var pos=h.getTransform().position();
        var line=horizon(new Vector3d(target).sub(pos),h.getVelocity().length());
        var leg=Flight.next(line,map::clear);
        if(leg==null){Helm.say("Passage bloqué • "+reason);return;}
        if(leg==line)reason="Trajet direct libre";
        viewer=h;previewStart=new Vector3d(pos);previewLeg=leg;previewTicks=120;previewBend=leg!=line;
        Helm.say((previewBend?"Détour":"Trajet direct")+" • aperçu local "+Helm.fmt(leg.length())+" m • "+Helm.offsets(leg));
    }
    static void previewTick(){
        if(viewer==null)return;
        if(previewTicks--<=0 || Helm.cockpit()!=viewer || Helm.ship!=null){viewer=null;return;}
        if(previewTicks%5==0)draw(previewStart,previewLeg,previewBend);
    }
    static Vector3d waypoint;
    static int hold;
    static void reset(){waypoint=null;hold=0;viewer=null;}
    static Vector3d fly(ShipEntity h,Vector3dc goal,int tick){
        var pos=h.getTransform().position();
        var velocity=h.getVelocity();
        var gap=new Vector3d(goal).sub(pos);
        if(waypoint!=null && waypoint.distance(pos)<.9){waypoint=null;hold=1;}
        if(tick%5==1 || hold>0){
            if(hold>0 && tick%10!=1)return new Vector3d();
            var map=new Route(h);
            var zero=new Vector3d();
            var brake=new Vector3d(velocity).mul(Math.max(.6,velocity.length()*.6));
            if(brake.length()>48 || (brake.length()>.3 && !map.clear(zero,brake))){
                if(hold++==0)Helm.say("Ralentissement • "+reason);
                if(hold>12)Helm.stop("Freinage insuffisant • reprends les commandes.");
                return new Vector3d();
            }
            var line=horizon(gap,velocity.length());
            if(waypoint!=null && !map.clear(zero,new Vector3d(waypoint).sub(pos)))waypoint=null;
            if(waypoint==null){
                var leg=Flight.next(line,map::clear);
                if(leg==null){
                    if(hold++==0)Helm.say("Freinage • "+reason);
                    if(hold>10)Helm.stop("Aucun détour libre détecté.");
                    return new Vector3d();
                }
                if(leg!=line){
                    waypoint=new Vector3d(pos).add(leg);
                    Helm.say("Détour • "+reason+" • "+Helm.offsets(leg));
                    hold=1;
                    return new Vector3d();
                }
            }
            if(waypoint==null)reason="Trajet direct libre";
            hold=0;
            draw(pos,waypoint==null?line:new Vector3d(waypoint).sub(pos),waypoint!=null);
        }
        if(waypoint!=null)gap.set(waypoint).sub(pos);
        return Flight.guide(gap,velocity,waypoint==null?3:1.4);
    }
}

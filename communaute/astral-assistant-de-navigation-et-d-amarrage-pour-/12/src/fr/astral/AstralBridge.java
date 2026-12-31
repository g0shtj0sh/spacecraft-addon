package fr.astral;
import com.spacecraft.ship.dock.*;
import fr.astral.servermix.PortAccess;
import com.spacecraft.ship.ShipEntity;
import java.util.*;
import org.joml.Vector3d;
public final class AstralBridge {
 private static final Map<ShipDockState,Map<Long,Boolean>> roles=new WeakHashMap<>();
 public static void mark(ShipDockState d,long key,boolean receiver){roles.computeIfAbsent(d,k->new HashMap<>()).put(key,receiver);}
 public static Boolean read(ShipDockState d,long key){var m=roles.get(d);return m==null?null:m.get(key);}
 public static void clear(ShipDockState d){roles.remove(d);}
 static List<ShipEntity> parts(ShipEntity s){
   var c=s.dock().cluster();return c==null?List.of(s):c.members();
 }
 static boolean approaches(ShipEntity s,ShipEntity t){
    for(var p:parts(s))if(Intent.approaches(p,t.getUUID()))return true;
    return false;
 }
 public static void connected(Object first,Object second,boolean auto){
    PortAccess a=(PortAccess)first,b=(PortAccess)second;
    ShipEntity x=a.astralShip(),y=b.astralShip();if(x==null||y==null)return;
    boolean receiver=Order.firstReceives(approaches(x,y),approaches(y,x),auto,
       a.astralCenter(new Vector3d()).y-a.astralNormal(new Vector3d()).y*.5,
       b.astralCenter(new Vector3d()).y-b.astralNormal(new Vector3d()).y*.5,
       x.getVelocity().lengthSquared(),y.getVelocity().lengthSquared());
    mark(x.dock(),a.astralPosition().asLong(),receiver);mark(y.dock(),b.astralPosition().asLong(),!receiver);
 }
 public static ShipEntity choose(ShipCluster c,ShipEntity original){
   var ships=c.members();
   if(!c.isDynamic()||ships.size()<2)return original;
   var byId=new HashMap<UUID,ShipEntity>();var order=new Order<ShipEntity>();
   for(var s:ships)byId.put(s.getUUID(),s);
   for(var s:ships)for(var l:s.dock().links())if(l.kind()!=DockLink.Kind.CONNECTOR && l.other() instanceof Endpoint.ShipEndpoint ep){
     var t=byId.get(ep.ship());if(t!=null)order.join(s,t);
   }
   ShipEntity anchor=null;
   for(var s:ships)for(var l:s.dock().links())if(l.kind()==DockLink.Kind.CONNECTOR && l.other() instanceof Endpoint.ShipEndpoint ep){
     var t=byId.get(ep.ship());if(t==null || s.getUUID().compareTo(t.getUUID())>=0)continue;
     Boolean recv=read(s.dock(),l.selfPos().asLong());
     if(recv==null){
       Boolean opposite=read(t.dock(),l.otherPos().asLong());
       recv=opposite!=null?!opposite:s.getY()>=t.getY();
       mark(s.dock(),l.selfPos().asLong(),recv);mark(t.dock(),l.otherPos().asLong(),!recv);
     }
     anchor=recv?s:t;order.link(recv?t:s,anchor);
   }
   if(anchor==null)return original;
   var root=order.root(anchor);
   ShipEntity best=null;
   for(var s:ships)if(order.unit(s)==root && s.seats().hasControls()){
      if(s==original && s.seats().hasCommander())return s;
      if(best==null || (!best.seats().hasCommander() && s.seats().hasCommander()))best=s;
   }
   return best;
 }
}

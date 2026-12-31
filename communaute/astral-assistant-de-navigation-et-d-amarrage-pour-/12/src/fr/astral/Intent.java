package fr.astral;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.*;
import net.fabricmc.fabric.api.networking.v1.*;
import com.spacecraft.ship.ShipEntity;
import java.util.*;

public record Intent(int pilot,int target) implements CustomPacketPayload {
 public static final Type<Intent> ID=new Type<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("astral","approach"));
 public Type<Intent> type(){return ID;}
 private record Entry(UUID target,long until,UUID player){}
 private static final Map<ShipEntity,Entry> pending=new WeakHashMap<>();
 public static void init(){
  PayloadTypeRegistry.serverboundPlay().register(ID,StreamCodec.composite(ByteBufCodecs.INT,Intent::pilot,ByteBufCodecs.INT,Intent::target,Intent::new));
  ServerPlayNetworking.registerGlobalReceiver(ID,(m,ctx)->{
    var p=ctx.player(); var level=p.level();
    if(level.getEntity(m.pilot) instanceof ShipEntity s && s.commander()==p &&
       level.getEntity(m.target) instanceof ShipEntity t && t!=s)
        pending.put(s,new Entry(t.getUUID(),level.getGameTime()+160,p.getUUID()));
  });
 }
 public static boolean approaches(ShipEntity s,UUID target){
   Entry e=pending.get(s);
   return e!=null && e.target.equals(target) && s.level().getGameTime()<=e.until &&
    s.commander()!=null && e.player.equals(s.commander().getUUID());
 }
}

package fr.astral;
import com.spacecraft.client.logic.ClientToolbar;
import com.spacecraft.logic.ActionTarget;
import com.spacecraft.network.payload.SeatToolbarPayload;
import com.spacecraft.content.block.ship.ConnectorBlock;
import com.spacecraft.ship.ShipEntity;
import net.minecraft.world.level.block.Block;
import java.util.*;

final class Release {
    record Key(int bar,int slot,long id,String name){}
    static long id(Helm.Port p){
        var host=p.hull().existingBlockEntityHost();
        if(host!=null){
            var obj=host.get(p.pos());
            if(obj!=null && obj.assignedBlockId()!=0)return obj.assignedBlockId();
        }
        var tag=p.hull().getStorage().getBlockEntityData(p.pos());
        return tag==null?0:tag.getLongOr("block_id",0);
    }
    static Key read(int i){
        var tb=ClientToolbar.toolbar();
        if(tb==null || i<0 || i>=9)return null;
        int bar=ClientToolbar.bar();
        var button=tb.bar(bar).slot(i);
        if(button==null || button.has(SeatToolbarPayload.MISSING))return null;
        var a=button.action().orElse(null);
        if(a==null || !"unlock".equals(a.actionId()) || !(a.target() instanceof ActionTarget.BlockRef ref)
            || !(Block.byItem(button.icon()) instanceof ConnectorBlock))return null;
        return new Key(bar,i,ref.blockId(),button.name().isBlank()?"Connecteur":button.name());
    }
    static List<Key> keys(){
        var result=new ArrayList<Key>();
        for(int i=0;i<9;i++){var k=read(i);if(k!=null)result.add(k);}
        return result;
    }
    static boolean same(Key proposed,Key current){
        return proposed!=null && proposed.id()!=0 && proposed.equals(current);
    }
    static void send(ShipEntity h,Key key,Helm.Port p){
        if(h!=Helm.cockpit() || key==null || !same(key,read(key.slot()))){
            Helm.say("Commande annulée • la barre ou le cockpit a changé.");return;
        }
        if(p!=null && (!p.locked() || !Helm.aboard(h,p.hull()) || id(p)!=key.id())){
            Helm.say("Commande annulée • connecteur modifié ou déjà libre.");return;
        }
        Arms.clear(); Route.reset();
        ClientToolbar.trigger(key.slot());
        Helm.say("Déverrouillage demandé • case "+(key.slot()+1)+" • vérifie le témoin du connecteur.");
    }
}

package fr.astral.servermix;
import fr.astral.AstralBridge;
import com.spacecraft.ship.dock.*;
import net.minecraft.world.level.storage.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=ShipDockState.class,remap=false)
abstract class SaveMixin {
 @Inject(method="save",at=@At("RETURN"))
 private void astral$write(ValueOutput out,CallbackInfo ci){
   var d=(ShipDockState)(Object)this;
   for(var l:d.links())if(l.kind()==DockLink.Kind.CONNECTOR){
     long pos=l.selfPos().asLong();Boolean role=AstralBridge.read(d,pos);
     if(role!=null)out.putInt("AstralReceiver_"+pos,role?1:0);
   }
 }
 @Inject(method="load",at=@At("RETURN"))
 private void astral$read(ValueInput in,CallbackInfo ci){
   var d=(ShipDockState)(Object)this;AstralBridge.clear(d);
   for(var l:d.links())if(l.kind()==DockLink.Kind.CONNECTOR){
     long pos=l.selfPos().asLong();
     int role=in.getIntOr("AstralReceiver_"+pos,-1);
     if(role>=0)AstralBridge.mark(d,pos,role==1);
   }
 }
}

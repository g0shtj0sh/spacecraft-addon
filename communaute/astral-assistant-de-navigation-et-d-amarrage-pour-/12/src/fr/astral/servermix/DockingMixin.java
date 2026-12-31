package fr.astral.servermix;
import fr.astral.AstralBridge;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.dock.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=DockingService.class,remap=false)
abstract class DockingMixin {
 @Unique private boolean astral$auto;
 @Shadow private static boolean mayCommand(ShipCluster c,ShipEntity s){throw new AssertionError();}
 @Inject(method="autoLockConnectors",at=@At("HEAD"))
 private void astral$start(long tick,CallbackInfo ci){astral$auto=true;}
 @Inject(method="autoLockConnectors",at=@At("RETURN"))
 private void astral$end(long tick,CallbackInfo ci){astral$auto=false;}
 @Inject(method="createConnectorLink",at=@At("RETURN"))
 private void astral$remember(@Coerce Object a,@Coerce Object b,boolean axial,CallbackInfo ci){
   AstralBridge.connected(a,b,astral$auto);
 }
 @Redirect(method="updateControl",at=@At(value="INVOKE",target="Lcom/spacecraft/ship/dock/ShipCluster;setControlMember(Lcom/spacecraft/ship/ShipEntity;)V",ordinal=1))
 private void astral$select(ShipCluster c,ShipEntity original){
   var s=AstralBridge.choose(c,original);
   if(s!=null && s.commander()!=null && !mayCommand(c,s))s=null;
   ((ClusterAccess)(Object)c).astralSetControl(s);
 }
}

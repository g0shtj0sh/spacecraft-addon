package fr.astral.servermix;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.dock.ShipCluster;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value=ShipCluster.class, remap=false)
public interface ClusterAccess {
    @Invoker("setControlMember") void astralSetControl(ShipEntity ship);
}

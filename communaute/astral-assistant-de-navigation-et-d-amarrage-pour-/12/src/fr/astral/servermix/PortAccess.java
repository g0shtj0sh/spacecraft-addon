package fr.astral.servermix;

import com.spacecraft.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets="com.spacecraft.ship.dock.ConnectorEnd", remap=false)
public interface PortAccess {
    @Invoker("ship") ShipEntity astralShip();
    @Invoker("pos") BlockPos astralPosition();
    @Invoker("faceCenterWorld") Vector3d astralCenter(Vector3d dest);
    @Invoker("normalWorld") Vector3d astralNormal(Vector3d dest);
}

package fr.scaddons.creatif.mixin;

import com.spacecraft.content.blockentity.mech.JointBaseBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.dock.LocalTransform;
import com.spacecraft.ship.joint.JointAxis;
import com.spacecraft.ship.joint.JointHeads;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Liaison d'une tête à sa base, celle que SpaceCraft fait lui-même à la création d'une tête. */
@Mixin(JointHeads.class)
public interface JointHeadsAccess {
    @Invoker("link")
    static void sca$link(ServerLevel level, JointBaseBlockEntity base, ShipEntity baseShip, ShipEntity head, BlockPos headPos, JointAxis axis,
                         LocalTransform zero, double value) {
        throw new AssertionError();
    }
}

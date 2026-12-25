package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.ship.math.AxisRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BlueprintPrinter.class)
public interface BlueprintPrinterAccess {
    @Invoker("toLocal")
    static BlockPos sca$toLocal(int x, int y, int z, BoundingBox rotated, AxisRotation rotation) {
        throw new AssertionError();
    }

    @Invoker("rotatedBox")
    static BoundingBox sca$rotatedBox(BoundingBox plan, AxisRotation rotation) {
        throw new AssertionError();
    }

    @Invoker("deniedCell")
    static BlockPos sca$deniedCell(net.minecraft.server.level.ServerLevel level, net.minecraft.server.level.ServerPlayer actor,
                                   com.spacecraft.ship.storage.ShipBlockStorage storage, BlockPos min, java.util.List<BlockPos> headCells) {
        throw new AssertionError();
    }
}

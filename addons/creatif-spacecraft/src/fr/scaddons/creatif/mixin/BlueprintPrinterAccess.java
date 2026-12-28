package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.ship.math.AxisRotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BlueprintPrinter.class)
public interface BlueprintPrinterAccess {
    @Invoker("rotatedBox")
    static BoundingBox sca$rotatedBox(BoundingBox plan, AxisRotation rotation) {
        throw new AssertionError();
    }
}

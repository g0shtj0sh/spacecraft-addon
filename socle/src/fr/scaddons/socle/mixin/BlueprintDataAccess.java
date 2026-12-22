package fr.scaddons.socle.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.ship.storage.ShipBlockStorage;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lecture des blocs d'un plan + création d'une copie (encodage des plans qui contiennent nos blocs). */
@Mixin(BlueprintData.class)
public interface BlueprintDataAccess {
    @Accessor("blocks")
    ShipBlockStorage sca$blocks();

    @Invoker("keptBounds")
    static net.minecraft.world.level.levelgen.structure.BoundingBox sca$bornes(ShipBlockStorage source) {
        throw new AssertionError();
    }

    @Invoker("<init>")
    static BlueprintData sca$creer(UUID id, String name, UUID author, String authorName, long created, BlockPos anchor,
                                  Direction anchorFacing, ShipBlockStorage blocks, int version) {
        throw new AssertionError();
    }
}

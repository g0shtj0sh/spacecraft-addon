package fr.scaddons.socle.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.SocleVaisseau;
import fr.scaddons.socle.plan.Plans;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Copie d'un vaisseau en plan : ses marques suivent (même décalage que ses blocs). */
@Mixin(BlueprintData.class)
public abstract class BlueprintDataMixin {
    @Shadow
    private static BoundingBox keptBounds(ShipBlockStorage source) {
        throw new AssertionError();
    }

    @Inject(method = "capture", at = @At("RETURN"))
    private static void socle$capture(UUID id, String name, UUID author, String authorName, long created, ShipBlockStorage source,
                                        Predicate<BlockState> isAnchor, CallbackInfoReturnable<BlueprintData> cir) {
        Marques m = SocleVaisseau.de(source);
        if (m.isEmpty()) return;
        BoundingBox box = keptBounds(source);
        if (box == null) return;
        ShipBlockStorage plan = Plans.stockage(cir.getReturnValue());
        Marques out = new Marques();
        m.forEach((p, v) -> {
            int x = BlockPos.getX(p) - box.minX(), y = BlockPos.getY(p) - box.minY(), z = BlockPos.getZ(p) - box.minZ();
            if (!plan.getBlockState(x, y, z).isAir()) out.set(BlockPos.asLong(x, y, z), v);
        });
        SocleVaisseau.poser(plan, out);
    }
}

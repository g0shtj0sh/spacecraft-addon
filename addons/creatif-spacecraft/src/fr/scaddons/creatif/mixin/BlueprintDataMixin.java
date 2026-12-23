package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import fr.scaddons.creatif.reglages.Plans;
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

    /** Même plan, réglages différents = pas le même plan (SpaceCraft partage en mémoire les plans « identiques »). */
    @Inject(method = "sameAs", at = @At("RETURN"), cancellable = true)
    private void creatif$memesReglages(BlueprintData other, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !fr.scaddons.creatif.reglages.Reglages.pareils((BlueprintData) (Object) this, other)) cir.setReturnValue(false);
    }

    @Inject(method = "capture", at = @At("RETURN"))
    private static void creatif$capture(UUID id, String name, UUID author, String authorName, long created, ShipBlockStorage source,
                                        Predicate<BlockState> isAnchor, CallbackInfoReturnable<BlueprintData> cir) {
        Marques m = MarquesVaisseau.de(source);
        if (m.isEmpty()) return;
        BoundingBox box = keptBounds(source);
        if (box == null) return;
        ShipBlockStorage plan = Plans.stockage(cir.getReturnValue());
        Marques out = new Marques();
        m.forEach((p, v) -> {
            int x = BlockPos.getX(p) - box.minX(), y = BlockPos.getY(p) - box.minY(), z = BlockPos.getZ(p) - box.minZ();
            if (!plan.getBlockState(x, y, z).isAir()) out.set(BlockPos.asLong(x, y, z), v);
        });
        MarquesVaisseau.poser(plan, out);
    }
}

package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.math.AxisRotation;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import fr.scaddons.creatif.reglages.Plans;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Impression d'un plan (commande /blueprint print, Blueprint créatif) : le vaisseau imprimé reçoit les marques du
 * plan, tournées comme ses blocs ; un bloc à plusieurs cases les reçoit sur toutes ses cases.
 */
@Mixin(targets = "com.spacecraft.blueprint.BlueprintPrinter$Layout")
public abstract class BlueprintPrinterLayoutMixin {
    @Shadow @Final ShipBlockStorage storage;

    @Inject(method = "build", at = @At("RETURN"))
    private void creatif$marques(BlueprintData plan, AxisRotation rotation, BlockPos min, CallbackInfoReturnable<Object> cir) {
        if (cir.getReturnValue() != null) return;
        Marques m = Plans.de(plan);
        if (m.isEmpty()) return;
        BoundingBox rotated = BlueprintPrinterAccess.sca$rotatedBox(plan.bounds(), rotation);
        Marques out = MarquesVaisseau.de(storage).copie();
        m.forEach((p, v) -> {
            BlockPos local = BlueprintPrinterAccess.sca$toLocal(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), rotated, rotation);
            BlockState st = storage.getBlockState(local);
            if (st.isAir()) return;
            out.set(local.asLong(), v);
            for (BlockPos c : MultiCellBlock.otherCells(local, st, storage::getBlockState)) out.set(c.asLong(), v);
        });
        MarquesVaisseau.poser(storage, out);
    }
}

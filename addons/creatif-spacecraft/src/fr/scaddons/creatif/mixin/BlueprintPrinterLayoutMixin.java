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
 * Impression d'un plan (commande /blueprint print, Blueprint créatif), grille par grille : le vaisseau imprimé reçoit les marques du
 * plan, tournées comme ses blocs ; un bloc à plusieurs cases les reçoit sur toutes ses cases.
 */
@Mixin(targets = "com.spacecraft.blueprint.BlueprintPrinter$Layout")
public abstract class BlueprintPrinterLayoutMixin {
    @Shadow @Final ShipBlockStorage storage;
    @Shadow @Final private BlueprintData plan;
    @Shadow @Final private int index;

    @Shadow abstract BlockPos local(BlockPos cell);

    @Inject(method = "build", at = @At("RETURN"))
    private void creatif$marques(CallbackInfoReturnable<Object> cir) {
        if (cir.getReturnValue() != null) return;
        Marques m = MarquesVaisseau.de(Plans.stockage(plan, index));
        if (m.isEmpty()) return;
        Marques out = MarquesVaisseau.de(storage).copie();
        m.forEach((p, v) -> {
            BlockPos local = local(BlockPos.of(p));
            BlockState st = storage.getBlockState(local);
            if (st.isAir()) return;
            out.set(local.asLong(), v);
            for (BlockPos c : MultiCellBlock.otherCells(local, st, storage::getBlockState)) out.set(c.asLong(), v);
        });
        MarquesVaisseau.poser(storage, out);
    }
}

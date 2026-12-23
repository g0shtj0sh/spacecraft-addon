package fr.scaddons.creatif.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.assembly.MergeService;
import com.spacecraft.ship.storage.ExtractedBlocks;
import com.spacecraft.ship.storage.ImportedBlock;
import fr.scaddons.creatif.marque.MarqueTransportee;
import it.unimi.dsi.fastutil.longs.LongCollection;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fusion de deux vaisseaux : SpaceCraft recopie chaque bloc de l'absorbé (nouvelle position, même ordre) avant
 * de l'importer dans le survivant ; on recopie la marque de chaque bloc dans sa copie.
 */
@Mixin(MergeService.class)
public abstract class MergeServiceMixin {
    @Unique private static ExtractedBlocks sca$extraits;

    @WrapOperation(method = "mergeUnchecked", at = @At(value = "INVOKE", target = "Lcom/spacecraft/ship/ShipEntity;copyBlocks(Lit/unimi/dsi/fastutil/longs/LongCollection;)Lcom/spacecraft/ship/storage/ExtractedBlocks;"))
    private static ExtractedBlocks creatif$extraits(ShipEntity absorbed, LongCollection positions, Operation<ExtractedBlocks> op) {
        ExtractedBlocks r = op.call(absorbed, positions);
        sca$extraits = r;
        return r;
    }

    @WrapOperation(method = "mergeUnchecked", at = @At(value = "INVOKE", target = "Lcom/spacecraft/ship/ShipEntity;importBlocks(Ljava/util/List;)Z"))
    private static boolean creatif$import(ShipEntity survivor, List<ImportedBlock> blocks, Operation<Boolean> op) {
        ExtractedBlocks src = sca$extraits;
        sca$extraits = null;
        if (src != null && src.blocks().size() == blocks.size()) {
            for (int i = 0; i < blocks.size(); i++) {
                int m = ((MarqueTransportee) (Object) src.blocks().get(i)).sca$marque();
                if (m != 0) ((MarqueTransportee) (Object) blocks.get(i)).sca$setMarque(m);
            }
        }
        return op.call(survivor, blocks);
    }
}

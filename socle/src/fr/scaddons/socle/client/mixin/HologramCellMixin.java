package fr.scaddons.socle.client.mixin;

import fr.scaddons.socle.client.CaseHologramme;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lecture d'une case de l'hologramme. */
@Mixin(targets = "com.spacecraft.client.projection.HologramMesh$Cell")
public abstract class HologramCellMixin implements CaseHologramme {
    @Shadow @Final private BlockPos pos;
    @Shadow @Final private BlockState state;
    @Shadow @Final private int kind;

    @Override
    public BlockPos sca$pos() {
        return pos;
    }

    @Override
    public BlockState sca$etat() {
        return state;
    }

    @Override
    public int sca$statut() {
        return kind;
    }
}

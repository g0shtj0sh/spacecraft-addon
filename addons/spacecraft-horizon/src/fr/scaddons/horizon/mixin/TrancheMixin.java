package fr.scaddons.horizon.mixin;

import fr.scaddons.horizon.lointain.Changements;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tout bloc posé ou cassé passe par ici, quelle que soit la cause. Voir {@link Changements}. */
@Mixin(LevelChunk.class)
public abstract class TrancheMixin implements Changements.Tranche {
    @Unique private final Changements.Suivi sc_horizon$suivi = new Changements.Suivi();

    @Override
    public Changements.Suivi sc_horizon$suivi() {
        return sc_horizon$suivi;
    }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void sc_horizon$noter(BlockPos pos, BlockState etat, int options, CallbackInfoReturnable<BlockState> retour) {
        Changements.noter((LevelChunk) (Object) this, retour.getReturnValue(), etat);
    }
}

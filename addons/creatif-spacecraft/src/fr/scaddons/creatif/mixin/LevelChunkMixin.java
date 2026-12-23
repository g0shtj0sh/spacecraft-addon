package fr.scaddons.creatif.mixin;

import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesMonde;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un bloc marqué remplacé par un AUTRE bloc (cassé, retiré par l'assemblage…) perd ses marques. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {
    @Shadow @Final Level level;

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void creatif$oublier(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
        BlockState old = cir.getReturnValue();
        if (old == null || old.isAir() || old.getBlock() == state.getBlock()) return;
        if (!(level instanceof ServerLevel sl)) return;
        Marques m = MarquesMonde.duChunk((LevelChunk) (Object) this);
        if (m != null && m.get(pos.asLong()) != 0) MarquesMonde.setBrut(sl, pos, 0);
    }
}

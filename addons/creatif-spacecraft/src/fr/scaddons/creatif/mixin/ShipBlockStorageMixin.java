package fr.scaddons.creatif.mixin;

import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.StockageMarques;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocs d'un vaisseau : on range nos marques à côté (champ à nous, jamais dans les données de SpaceCraft).
 * Même règle que l'usure de SpaceCraft : un bloc remplacé par un autre bloc perd ses marques.
 */
@Mixin(ShipBlockStorage.class)
public abstract class ShipBlockStorageMixin implements StockageMarques, fr.scaddons.creatif.reglages.StockageReglages {
    @Unique private volatile Marques sca$marques;

    @Unique private volatile fr.scaddons.creatif.reglages.Reglages sca$reglages;

    @Override
    public fr.scaddons.creatif.reglages.Reglages sca$reglages() {
        return sca$reglages;
    }

    @Override
    public void sca$setReglages(fr.scaddons.creatif.reglages.Reglages reglages) {
        this.sca$reglages = reglages;
    }

    @Unique private volatile fr.scaddons.creatif.reglages.Tetes sca$tetes;

    @Unique private volatile fr.scaddons.creatif.reglages.Signature sca$signature;

    @Override
    public fr.scaddons.creatif.reglages.Tetes sca$tetes() {
        return sca$tetes;
    }

    @Override
    public void sca$setTetes(fr.scaddons.creatif.reglages.Tetes tetes) {
        this.sca$tetes = tetes;
    }

    @Override
    public fr.scaddons.creatif.reglages.Signature sca$signature() {
        return sca$signature;
    }

    @Override
    public void sca$setSignature(fr.scaddons.creatif.reglages.Signature signature) {
        this.sca$signature = signature;
    }

    @Unique private volatile fr.scaddons.creatif.reglages.Bras sca$bras;

    @Override
    public fr.scaddons.creatif.reglages.Bras sca$bras() {
        return sca$bras;
    }

    @Override
    public void sca$setBras(fr.scaddons.creatif.reglages.Bras bras) {
        this.sca$bras = bras;
    }

    @Shadow public abstract BlockState getBlockState(int x, int y, int z);

    @Override
    public Marques sca$marques() {
        return sca$marques;
    }

    @Override
    public void sca$setMarques(Marques marques) {
        this.sca$marques = marques;
    }

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
    private void creatif$oublier(int x, int y, int z, BlockState state, CallbackInfoReturnable<BlockState> cir) {
        Marques m = sca$marques;
        if (m == null) return;
        long key = BlockPos.asLong(x, y, z);
        if (m.get(key) == 0) return;
        BlockState old = getBlockState(x, y, z);
        if (old.isAir() || old.is(state.getBlock())) return;
        Marques next = m.copie();
        next.set(key, 0);
        sca$marques = next.isEmpty() ? null : next;
    }
}

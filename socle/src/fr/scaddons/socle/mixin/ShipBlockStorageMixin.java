package fr.scaddons.socle.mixin;

import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.Migration;
import fr.scaddons.socle.StockageMarques;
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
public abstract class ShipBlockStorageMixin implements StockageMarques, fr.scaddons.socle.plan.StockageReglages {
    @Unique private volatile Marques sca$marques;
    @Unique private static final ThreadLocal<Marques> SCA$REPRISE = new ThreadLocal<>();

    @Unique private volatile fr.scaddons.socle.plan.Reglages sca$reglages;

    @Override
    public fr.scaddons.socle.plan.Reglages sca$reglages() {
        return sca$reglages;
    }

    @Override
    public void sca$setReglages(fr.scaddons.socle.plan.Reglages reglages) {
        this.sca$reglages = reglages;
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
    private void socle$oublier(int x, int y, int z, BlockState state, CallbackInfoReturnable<BlockState> cir) {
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

    /** Ancienne sauvegarde de vaisseau : reprise des anciennes propriétés d'état (voir Migration). */
    @Inject(method = "decode", at = @At("HEAD"))
    private static void socle$repriseAvant(Tag tag, CallbackInfoReturnable<ShipBlockStorage.DecodeResult> cir) {
        SCA$REPRISE.set(Migration.vaisseau(tag));
    }

    @Inject(method = "decode", at = @At("RETURN"))
    private static void socle$repriseApres(Tag tag, CallbackInfoReturnable<ShipBlockStorage.DecodeResult> cir) {
        Marques m = SCA$REPRISE.get();
        SCA$REPRISE.remove();
        if (m != null && !m.isEmpty()) ((StockageMarques) (Object) cir.getReturnValue().storage()).sca$setMarques(m);
    }
}

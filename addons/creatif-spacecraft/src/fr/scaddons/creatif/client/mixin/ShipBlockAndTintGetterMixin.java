package fr.scaddons.creatif.client.mixin;

import com.spacecraft.client.render.ship.ShipBlockAndTintGetter;
import com.spacecraft.ship.math.ShipTransform;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.client.PorteMarques;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vue de rendu d'un vaisseau : retrouve la marque d'un bloc (position du getter - origine = position locale). */
@Mixin(ShipBlockAndTintGetter.class)
public abstract class ShipBlockAndTintGetterMixin implements PorteMarques {
    @Unique private Marques sca$marques;
    @Unique private BlockPos sca$origine = BlockPos.ZERO;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void creatif$init(@Coerce Object blocks, @Coerce Object light, BlockPos seedOrigin, ClientLevel level, ShipTransform transform,
                              CallbackInfo ci) {
        if (blocks instanceof PorteMarques p) sca$marques = p.sca$marques();
        sca$origine = seedOrigin;
    }

    @Override
    public Marques sca$marques() {
        return sca$marques;
    }

    @Override
    public void sca$setMarques(Marques m) {
        sca$marques = m;
    }

    @Override
    public BlockPos sca$local(BlockPos pos) {
        return pos.subtract(sca$origine);
    }

    @Override
    public int sca$marque(BlockPos pos) {
        Marques m = sca$marques;
        if (m == null || m.isEmpty()) return 0;
        return m.get(BlockPos.asLong(pos.getX() - sca$origine.getX(), pos.getY() - sca$origine.getY(), pos.getZ() - sca$origine.getZ()));
    }
}

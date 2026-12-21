package fr.scaddons.socle.client.mixin;

import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.SocleVaisseau;
import fr.scaddons.socle.client.PorteMarques;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Copie d'une section de vaisseau pour le maillage : elle emporte les marques du vaisseau (lecture seule). */
@Mixin(targets = "com.spacecraft.client.render.ship.SectionSnapshot")
public abstract class SectionSnapshotMixin implements PorteMarques {
    @Unique private Marques sca$marques;

    @Override
    public Marques sca$marques() {
        return sca$marques;
    }

    @Override
    public void sca$setMarques(Marques m) {
        this.sca$marques = m;
    }

    @Inject(method = "capture", at = @At("RETURN"))
    private static void socle$capture(long key, ShipBlockStorage storage, Long2ObjectOpenHashMap<?> copies, CallbackInfoReturnable<Object> cir) {
        Object r = cir.getReturnValue();
        if (r instanceof PorteMarques p) p.sca$setMarques(SocleVaisseau.de(storage));
    }
}

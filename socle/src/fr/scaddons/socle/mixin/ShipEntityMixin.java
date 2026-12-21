package fr.scaddons.socle.mixin;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.storage.ExtractedBlocks;
import com.spacecraft.ship.storage.ImportedBlock;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.socle.MarqueTransportee;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.Socle;
import fr.scaddons.socle.SocleVaisseau;
import it.unimi.dsi.fastutil.longs.LongCollection;
import java.util.List;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vaisseau : les marques suivent la copie de blocs (séparation, fusion), l'import, la sauvegarde de l'entité
 * (clé « sc_addons_core », À CÔTÉ des « blocks » de SpaceCraft, qui refuse toute clé inconnue dans ses blocs)
 * et, côté client, le remplacement du stockage.
 */
@Mixin(ShipEntity.class)
public abstract class ShipEntityMixin {
    @Shadow private ShipBlockStorage storage;
    @Shadow private boolean unreadable;
    /** Vaisseau illisible (SpaceCraft le garde figé) : on garde ses marques telles quelles pour les réécrire. */
    @Unique private Marques sca$brutes;

    @Unique
    private ShipEntity sca$self() {
        return (ShipEntity) (Object) this;
    }

    @Inject(method = "copyBlocks", at = @At("RETURN"))
    private void socle$copie(LongCollection positions, CallbackInfoReturnable<ExtractedBlocks> cir) {
        Marques src = SocleVaisseau.de(storage);
        if (src.isEmpty()) return;
        ExtractedBlocks r = cir.getReturnValue();
        Marques dst = new Marques();
        for (ImportedBlock b : r.blocks()) {
            int m = src.get(b.local().asLong());
            if (m != 0) {
                dst.set(b.local().asLong(), m);
                ((MarqueTransportee) (Object) b).sca$setMarque(m);
            }
        }
        if (!dst.isEmpty()) SocleVaisseau.poser(r.storage(), dst);
    }

    @Inject(method = "importBlocks", at = @At("RETURN"))
    private void socle$import(List<ImportedBlock> blocks, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        Marques next = null;
        for (ImportedBlock b : blocks) {
            int m = ((MarqueTransportee) (Object) b).sca$marque();
            if (m == 0) continue;
            if (next == null) next = SocleVaisseau.de(storage).copie();
            next.set(b.local().asLong(), m);
        }
        if (next != null) {
            SocleVaisseau.poser(storage, next);
            SocleVaisseau.aEnvoyer(sca$self());
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void socle$sauver(ValueOutput output, CallbackInfo ci) {
        Marques m = unreadable ? sca$brutes : SocleVaisseau.de(storage);
        if (m != null && !m.isEmpty()) output.store(Socle.MOD_ID, Marques.CODEC, m);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void socle$lire(ValueInput input, CallbackInfo ci) {
        Marques lu = input.read(Socle.MOD_ID, Marques.CODEC).orElse(null);
        if (unreadable) {
            sca$brutes = lu;
            return;
        }
        // reprise d'une ancienne sauvegarde (déjà posée par decode) + marques sauvegardées : les sauvegardées l'emportent
        Marques m = Marques.fusion(SocleVaisseau.de(storage), lu);
        SocleVaisseau.poser(storage, m);
        SocleVaisseau.aEnvoyer(sca$self());
    }

    /** Client : SpaceCraft remplace le stockage (contenu reçu, fusion…) : on y remet les marques connues du vaisseau. */
    @Inject(method = "replaceStorage", at = @At("TAIL"))
    private void socle$nouveauStockage(ShipBlockStorage newStorage, CallbackInfo ci) {
        if (sca$self().level() != null && sca$self().level().isClientSide() && Socle.CLIENT_RESTAURE != null) {
            Socle.CLIENT_RESTAURE.accept(sca$self());
        }
    }
}

package fr.scaddons.creatif.mixin;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.storage.ExtractedBlocks;
import com.spacecraft.ship.storage.ImportedBlock;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Anciennes;
import fr.scaddons.creatif.marque.MarqueTransportee;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.marque.MarquesVaisseau;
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
 * (clé « sc_creatif », À CÔTÉ des « blocks » de SpaceCraft, qui refuse toute clé inconnue dans ses blocs)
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
    private void creatif$copie(LongCollection positions, CallbackInfoReturnable<ExtractedBlocks> cir) {
        Marques src = MarquesVaisseau.de(storage);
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
        if (!dst.isEmpty()) MarquesVaisseau.poser(r.storage(), dst);
    }

    @Inject(method = "importBlocks", at = @At("RETURN"))
    private void creatif$import(List<ImportedBlock> blocks, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        Marques next = null;
        for (ImportedBlock b : blocks) {
            int m = ((MarqueTransportee) (Object) b).sca$marque();
            if (m == 0) continue;
            if (next == null) next = MarquesVaisseau.de(storage).copie();
            next.set(b.local().asLong(), m);
        }
        if (next != null) {
            MarquesVaisseau.poser(storage, next);
            MarquesVaisseau.aEnvoyer(sca$self());
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void creatif$sauver(ValueOutput output, CallbackInfo ci) {
        Marques m = unreadable ? sca$brutes : MarquesVaisseau.de(storage);
        // toujours écrite, même vide : sinon l'ancien violet serait repris à chaque lecture
        if (m != null) output.store(Creatif.MOD_ID, Marques.CODEC, m);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void creatif$lire(ValueInput input, CallbackInfo ci) {
        Marques lu = input.read(Creatif.MOD_ID, Marques.CODEC).orElse(null);
        if (unreadable) {
            sca$brutes = lu;
            return;
        }
        MarquesVaisseau.poser(storage, lu != null ? lu : Anciennes.vaisseau(sca$self(), input));
        MarquesVaisseau.aEnvoyer(sca$self());
    }

    /** Client : SpaceCraft remplace le stockage (contenu reçu, fusion…) : on y remet les marques connues du vaisseau. */
    @Inject(method = "replaceStorage", at = @At("TAIL"))
    private void creatif$nouveauStockage(ShipBlockStorage newStorage, CallbackInfo ci) {
        if (sca$self().level() != null && sca$self().level().isClientSide() && MarquesVaisseau.CLIENT_RESTAURE != null) {
            MarquesVaisseau.CLIENT_RESTAURE.accept(sca$self());
        }
    }
}

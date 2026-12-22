package fr.scaddons.socle.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintSettings;
import fr.scaddons.socle.plan.Plans;
import java.io.IOException;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fichiers de plan (.nbt, bibliothèque, envoi au serveur, téléchargement) : nos marques et nos blocs voyagent dans
 * une clé à part « sc_addons_core » ; le reste du fichier est exactement ce que SpaceCraft écrit (lisible sans nos addons).
 */
@Mixin(BlueprintFiles.class)
public abstract class BlueprintFilesMixin {
    @Unique private static final ThreadLocal<Boolean> SCA$DEDANS = new ThreadLocal<>();
    @Unique private static final ThreadLocal<Plans.Lu> SCA$LU = new ThreadLocal<>();

    @Inject(method = "encode", at = @At("HEAD"), cancellable = true)
    private static void socle$encode(BlueprintData data, CallbackInfoReturnable<CompoundTag> cir) throws IOException {
        if (Boolean.TRUE.equals(SCA$DEDANS.get())) return;
        Plans.Copie copie = Plans.copieSansNosBlocs(data);
        CompoundTag extra = Plans.versNbt(Plans.de(data), copie == null ? null : copie.originaux(), fr.scaddons.socle.plan.Reglages.de(data));
        if (extra == null) return;
        BlueprintData cible = copie == null ? data : BlueprintDataAccess.sca$creer(data.id(), data.name(), data.author(), data.authorName(),
            data.created(), data.anchor(), data.anchorFacing(), copie.stockage(), data.version());
        CompoundTag tag;
        SCA$DEDANS.set(true);
        try {
            tag = BlueprintFiles.encode(cible);
        } finally {
            SCA$DEDANS.remove();
        }
        tag.put(Plans.CLE, extra);
        cir.setReturnValue(tag);
    }

    @Inject(method = "decode", at = @At("HEAD"))
    private static void socle$avant(CompoundTag tag, BlueprintSettings.Limits limits, CallbackInfoReturnable<BlueprintFiles.Read> cir) {
        SCA$LU.set(Plans.lire(tag));
    }

    @Inject(method = "decode", at = @At("RETURN"))
    private static void socle$apres(CompoundTag tag, BlueprintSettings.Limits limits, CallbackInfoReturnable<BlueprintFiles.Read> cir) {
        Plans.Lu lu = SCA$LU.get();
        SCA$LU.remove();
        if (lu != null && cir.getReturnValue() != null) Plans.appliquer(cir.getReturnValue().data(), lu);
    }
}

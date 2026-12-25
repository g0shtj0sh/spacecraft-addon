package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintSettings;
import fr.scaddons.creatif.reglages.Plans;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fichiers de plan (.nbt, bibliothèque, envoi au serveur, téléchargement) : nos données dans une clé à part, le reste est celui de SpaceCraft. */
@Mixin(BlueprintFiles.class)
public abstract class BlueprintFilesMixin {
    @Inject(method = "encode", at = @At("RETURN"))
    private static void creatif$ecrire(BlueprintData data, CallbackInfoReturnable<CompoundTag> cir) throws java.io.IOException {
        CompoundTag nous = Plans.versNbt(data);
        if (nous != null) cir.getReturnValue().put(Plans.CLE, nous);
    }

    @Inject(method = "decode", at = @At("RETURN"))
    private static void creatif$lire(CompoundTag tag, BlueprintSettings.Limits limits, CallbackInfoReturnable<BlueprintFiles.Read> cir) {
        if (cir.getReturnValue() != null) Plans.relire(tag, cir.getReturnValue().data(), limits);
    }
}

package fr.scaddons.creatif.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintSettings;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.reglages.Plans;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Plan chargé dans un projecteur : nos données le suivent quand le monde ou le vaisseau est enregistré (SpaceCraft n'écrit que les siennes). */
@Mixin(ProjectorBlockEntity.class)
public abstract class ProjectorMixin {
    @Shadow private BlueprintData plan;

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void creatif$ecrire(ValueOutput output, CallbackInfo ci) {
        if (plan == null) return;
        try {
            CompoundTag nous = Plans.versNbt(plan);
            if (nous != null) output.store(Plans.CLE, CompoundTag.CODEC, nous);
        } catch (java.io.IOException | RuntimeException e) {
            Creatif.log("projecteur : réglages du plan non enregistrés (" + e + ")");
        }
    }

    @ModifyExpressionValue(method = "loadAdditional", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/world/level/storage/ValueInput;read(Ljava/lang/String;Lcom/mojang/serialization/Codec;)Ljava/util/Optional;"))
    private Optional<BlueprintData> creatif$lire(Optional<BlueprintData> lu, @Local(argsOnly = true) ValueInput input) {
        CompoundTag nous = lu.isEmpty() ? null : input.read(Plans.CLE, CompoundTag.CODEC).orElse(null);
        if (nous != null) {
            CompoundTag racine = new CompoundTag();
            racine.put(Plans.CLE, nous);
            Plans.relire(racine, lu.get(), BlueprintSettings.Limits.CEILING);
        }
        return lu;
    }
}

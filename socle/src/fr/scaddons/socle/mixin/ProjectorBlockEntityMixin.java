package fr.scaddons.socle.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.SocleVaisseau;
import fr.scaddons.socle.plan.Plans;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import fr.scaddons.socle.plan.Reglages;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Projecteur : le plan qu'il garde dans le monde retient ses marques (clé à part « sc_addons_core_marques »). */
@Mixin(ProjectorBlockEntity.class)
public abstract class ProjectorBlockEntityMixin {
    @Shadow private BlueprintData plan;

    @Inject(method = "saveAdditional", at = @At("RETURN"))
    private void socle$sauver(ValueOutput output, CallbackInfo ci) {
        if (plan == null) return;
        Marques m = Plans.de(plan);
        if (!m.isEmpty()) output.store("sc_addons_core_marques", Marques.CODEC, m);
        Reglages r = Reglages.de(plan);
        if (r != null) output.store("sc_addons_core_reglages", CompoundTag.CODEC, r.versNbt());
    }

    @Inject(method = "loadAdditional", at = @At("RETURN"))
    private void socle$lire(ValueInput input, CallbackInfo ci) {
        if (plan == null) return;
        input.read("sc_addons_core_reglages", CompoundTag.CODEC).ifPresent(t -> Reglages.ranger(plan, Reglages.lire(t)));
        input.read("sc_addons_core_marques", Marques.CODEC).ifPresent(m ->
            SocleVaisseau.poser(Plans.stockage(plan), Marques.fusion(Plans.de(plan), m)));
    }
}

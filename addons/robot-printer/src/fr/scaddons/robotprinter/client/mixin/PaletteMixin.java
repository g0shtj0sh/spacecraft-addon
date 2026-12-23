package fr.scaddons.robotprinter.client.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.scaddons.robotprinter.Fiche;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Palette : la station n'y est proposée que si le serveur la connaît (serveur avec SpaceCraft seul = palette d'origine). */
@Mixin(value = ConstructionDefinitions.class, remap = false)
public abstract class PaletteMixin {
    @Inject(method = "variants", at = @At("RETURN"), cancellable = true)
    private static void scrp$serveurSans(Block leader, CallbackInfoReturnable<List<ConstructionDefinitions.Entry>> cir) {
        List<ConstructionDefinitions.Entry> v = cir.getReturnValue();
        if (leader != Fiche.meneur() || v.isEmpty()) return;
        if (Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(Fiche.CANAL)) return;
        cir.setReturnValue(v.stream().filter(e -> e.block() != Fiche.bloc()).toList());
    }
}

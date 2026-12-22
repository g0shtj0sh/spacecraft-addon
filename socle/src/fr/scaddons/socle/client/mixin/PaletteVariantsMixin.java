package fr.scaddons.socle.client.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.scaddons.socle.construction.Fiches;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Palette : nos blocs n'y sont proposés que si le serveur les connaît (serveur avec SpaceCraft seul = palette d'origine). */
@Mixin(value = ConstructionDefinitions.class, remap = false)
public abstract class PaletteVariantsMixin {
    @Inject(method = "variants", at = @At("RETURN"), cancellable = true)
    private static void sca$serveurSans(Block leader, CallbackInfoReturnable<List<ConstructionDefinitions.Entry>> cir) {
        List<ConstructionDefinitions.Entry> v = cir.getReturnValue();
        if (v.isEmpty()) return;
        boolean enJeu = Minecraft.getInstance().getConnection() != null;
        List<ConstructionDefinitions.Entry> gardees = v.stream().filter(e -> {
            Fiches.Fiche f = Fiches.de(e.block());
            return f == null || enJeu && ClientPlayNetworking.canSend(f.canal());
        }).toList();
        if (gardees.size() != v.size()) cir.setReturnValue(gardees);
    }
}

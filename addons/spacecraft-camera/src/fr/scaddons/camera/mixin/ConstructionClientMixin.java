package fr.scaddons.camera.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.scaddons.camera.VueLibre;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Cible des outils de SpaceCraft (blocs en projection compris) et touches de rotation : au centre de l'image. */
@Pseudo
@Mixin(targets = "com.spacecraft.client.construction.ConstructionClient")
abstract class ConstructionClientMixin {
    @WrapMethod(method = "tick", require = 0)
    private static void sc_camera$cible(Minecraft mc, Operation<Void> suite) {
        VueLibre.viser(() -> suite.call(mc));
    }
}

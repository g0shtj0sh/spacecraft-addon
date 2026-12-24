package fr.scaddons.camera.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.scaddons.camera.VueLibre;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Aperçu du Construction Tool : orienté comme le bloc que le clic posera. Sans effet si SpaceCraft est absent. */
@Pseudo
@Mixin(targets = "com.spacecraft.client.construction.ConstructionGhostRenderer")
abstract class ConstructionGhostRendererMixin {
    @WrapMethod(method = "collect", require = 0)
    private static void sc_camera$apercu(LevelRenderContext contexte, Operation<Void> suite) {
        VueLibre.viser(() -> suite.call(contexte));
    }
}

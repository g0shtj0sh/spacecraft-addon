package fr.scaddons.camera.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.scaddons.camera.VueLibre;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Minecraft.class, priority = 1500)
abstract class MinecraftMixin {
    @Shadow
    @Final
    public Options options;

    @ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;cycle()Lnet/minecraft/client/CameraType;"))
    private CameraType sc_camera$quatriemeVue(CameraType prevue) {
        return VueLibre.suivante(options.getCameraType(), prevue);
    }

    @WrapMethod(method = "handleKeybinds")
    private void sc_camera$tournerAvantDAgir(Operation<Void> suite) {
        if (!VueLibre.attendre()) suite.call();
    }

    @WrapMethod(method = "pick")
    private void sc_camera$viserAuCentre(float partiel, Operation<Void> suite) {
        VueLibre.viser(() -> suite.call(partiel));
    }
}

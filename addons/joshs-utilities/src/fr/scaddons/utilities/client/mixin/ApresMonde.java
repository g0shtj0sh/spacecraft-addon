package fr.scaddons.utilities.client.mixin;
import fr.scaddons.utilities.client.Rendu;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Juste après le monde (donc après l'image finale d'Iris), avant que le jeu efface la profondeur pour la main. */
@Mixin(GameRenderer.class)
public class ApresMonde {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lorg/joml/Matrix4fc;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V", shift = At.Shift.AFTER))
    private void ju$effets(DeltaTracker d, CallbackInfo ci) { Rendu.apresMonde(d); }
}

package fr.scaddons.resizer.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = GameRenderer.class, remap = false)
public interface VueAcces {
    @Invoker("bobView")
    void scresizer$balancement(CameraRenderState vue, PoseStack pose);
}

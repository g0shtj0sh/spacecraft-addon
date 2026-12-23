package fr.scaddons.medical.client.mixin;

import fr.scaddons.medical.client.HorlogeAtlas;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Compte les ticks d'animation de l'atlas des blocs, pour que l'arceau suive la lumière dessinée sur ses rails. */
@Mixin(TextureAtlas.class)
public abstract class TextureAtlasMixin {
    @Shadow
    public abstract Identifier location();

    @Inject(method = "upload", at = @At("TAIL"))
    private void sc_medical$depart(SpriteLoader.Preparations preparations, CallbackInfo ci) {
        if (location().equals(TextureAtlas.LOCATION_BLOCKS)) HorlogeAtlas.remettre();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void sc_medical$tick(CallbackInfo ci) {
        if (location().equals(TextureAtlas.LOCATION_BLOCKS)) HorlogeAtlas.avancer();
    }
}

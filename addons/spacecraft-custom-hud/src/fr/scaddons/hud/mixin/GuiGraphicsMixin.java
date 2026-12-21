package fr.scaddons.hud.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.scaddons.hud.Bounds;
import fr.scaddons.hud.Recorder;
import fr.scaddons.hud.ThemeCtx;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Trois rôles, actifs seulement quand l'addon le demande :
 * enregistrer les ordres d'un panneau (Recorder), mesurer une boîte (Bounds), remplacer les couleurs du thème (ThemeCtx).
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsMixin {
    private GuiGraphicsExtractor sca$self() {
        return (GuiGraphicsExtractor) (Object) this;
    }

    // ----- enregistrement -----

    @Inject(method = "fill(IIIII)V", at = @At("HEAD"), cancellable = true)
    private void sca$recordFill(int x0, int y0, int x1, int y1, int color, CallbackInfo ci) {
        if (Recorder.fill(sca$self(), x0, y0, x1, y1, color)) ci.cancel();
    }

    @Inject(method = "text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V", at = @At("HEAD"), cancellable = true)
    private void sca$recordString(Font font, String s, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (s != null && Recorder.text(sca$self(), Recorder.TEXT_STRING, font, s, x, y, color, shadow)) ci.cancel();
    }

    @Inject(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", at = @At("HEAD"), cancellable = true)
    private void sca$recordComponent(Font font, Component c, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (c != null && Recorder.text(sca$self(), Recorder.TEXT_COMPONENT, font, c, x, y, color, shadow)) ci.cancel();
    }

    @Inject(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), cancellable = true)
    private void sca$recordSequence(Font font, FormattedCharSequence seq, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (Recorder.text(sca$self(), Recorder.TEXT_SEQUENCE, font, seq, x, y, color, shadow)) {
            ci.cancel();
            return;
        }
        if (Bounds.active() && seq != null) Bounds.add(sca$self(), x, y, x + font.width(seq), y + 9);
    }

    // ----- boîte + thème -----

    @Inject(method = "innerFill", at = @At("HEAD"))
    private void sca$bounds(RenderPipeline pipeline, TextureSetup textures, int x0, int y0, int x1, int y1, int color, Integer color2, CallbackInfo ci) {
        if (Bounds.active()) Bounds.add(sca$self(), x0, y0, x1, y1);
    }

    @ModifyVariable(method = "innerFill", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int sca$fillColor(int color) {
        return ThemeCtx.map(color);
    }

    @ModifyVariable(method = "innerFill", at = @At("HEAD"), argsOnly = true)
    private Integer sca$fillColor2(Integer color2) {
        return color2 == null || !ThemeCtx.active() ? color2 : Integer.valueOf(ThemeCtx.map(color2));
    }

    @ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int sca$textColor(int color) {
        return ThemeCtx.map(color);
    }
}

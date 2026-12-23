package fr.scaddons.robotprinter.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Pour poser une image 3D (l'aperçu de plan de SpaceCraft) dans notre fenêtre. */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiAccess {
    @Accessor("guiRenderState")
    GuiRenderState scrp$etat();
}

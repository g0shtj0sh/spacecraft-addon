package fr.scaddons.creatif.client;

import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Partie d'écran qui réagit à la souris sans être un bouton : ni son de clic, ni Tab, et la recherche garde le clavier. */
abstract class Zone extends AbstractWidget {
    Zone(int largeur, int hauteur) {
        super(0, 0, largeur, hauteur, Component.empty());
    }

    @Override
    public boolean shouldTakeFocusAfterInteraction() {
        return false;
    }

    @Override
    public @Nullable ComponentPath nextFocusPath(FocusNavigationEvent event) {
        return null;
    }

    @Override
    public void playDownSound(SoundManager sons) {}

    @Override
    protected void handleCursor(GuiGraphicsExtractor g) {}

    @Override
    protected void updateWidgetNarration(NarrationElementOutput sortie) {}
}

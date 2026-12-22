package fr.spacemenu.space;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Ce qu'il faut pour dessiner une image de la scène : tout l'écran, en unités d'interface.
 *
 * @param time    secondes écoulées
 * @param lookX   position de la souris, de -1 (gauche) à 1 (droite)
 * @param lookY   de -1 (haut) à 1 (bas)
 */
public record SpaceSceneState(int x0, int y0, int x1, int y1, float time, float lookX, float lookY,
	Identifier skin, boolean slim, boolean player, @Nullable ScreenRectangle scissorArea) implements PictureInPictureRenderState {
	@Override
	public @Nullable ScreenRectangle bounds() {
		return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
	}

	@Override
	public float scale() {
		return 1.0F;
	}
}

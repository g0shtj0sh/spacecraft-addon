package fr.spaceguide;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.jspecify.annotations.Nullable;

/** Une image de la scène : le guide, l'instant et la caméra. */
record GuideView(int x0, int y0, int x1, int y1, Guide guide, double time, float yaw, float pitch, float zoom,
	@Nullable ScreenRectangle scissorArea) implements PictureInPictureRenderState {
	@Override
	public @Nullable ScreenRectangle bounds() {
		return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
	}

	@Override
	public float scale() {
		return 1.0F;
	}
}

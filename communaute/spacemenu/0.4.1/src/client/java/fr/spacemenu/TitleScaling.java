package fr.spacemenu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Agrandit l'écran titre quand l'échelle d'interface de Minecraft est petite pour la taille de l'écran :
 * tout est pensé pour une hauteur d'environ 270 unités, comme un écran 1080p en échelle automatique.
 */
public final class TitleScaling {
	private static final float DESIGN_HEIGHT = 270.0F;

	private TitleScaling() {
	}

	/** 1 = taille normale ; plus grand quand l'écran a beaucoup d'unités d'interface. */
	public static float factor() {
		Minecraft minecraft = Minecraft.getInstance();
		if (!(minecraft.gui.screen() instanceof TitleScreen)) {
			return 1.0F;
		}
		return Math.max(1.0F, minecraft.getWindow().getGuiScaledHeight() / DESIGN_HEIGHT);
	}
}

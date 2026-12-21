package fr.spacecraftsuit.client.gui;

import com.spacecraft.client.logic.LogicUi;
import fr.spacecraftsuit.client.Thumbnail;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Vignette : l'image de la pièce. Son nom s'écrit en haut du menu au survol, sans rien cacher. */
final class CardButton extends FlatButton {
	private final String place;
	private final String emptySign;
	private final Supplier<Thumbnail.@Nullable Subject> subject;

	/** @param emptySign ce qui s'affiche quand il n'y a rien à montrer */
	CardButton(
		int x, int y, int width, int height, Component name, String place, String emptySign,
		Supplier<Thumbnail.@Nullable Subject> subject, BooleanSupplier lit, Runnable action
	) {
		super(x, y, width, height, name, lit, action);
		this.place = place;
		this.emptySign = emptySign;
		this.subject = subject;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		frame(graphics);
		Thumbnail.Subject shown = subject.get();
		int w = width - 2;
		int h = height - 2;
		if (shown == null) {
			int color = isLit() ? LogicUi.AMBER : LogicUi.TEXT_DIM;
			label(graphics, Component.literal(emptySign), getX() + 3, getY() + (height - 7) / 2, width - 6, color, false);
			return;
		}
		Identifier image = Thumbnail.get(place, shown, w, h);
		graphics.blit(RenderPipelines.GUI_TEXTURED, image, getX() + 1, getY() + 1, 0, 0, w, h, w, h);
	}
}

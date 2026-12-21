package fr.spacecraftsuit.client.gui;

import com.spacecraft.client.logic.LogicUi;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Glissière plate avec son texte dedans. */
final class Slider extends AbstractWidget {
	private final int min;
	private final int max;
	private final IntFunction<Component> label;
	private final IntSupplier current;
	private final IntConsumer change;

	Slider(int x, int y, int width, int height, int min, int max, IntFunction<Component> label, IntSupplier current, IntConsumer change) {
		super(x, y, width, height, label.apply(current.getAsInt()));
		this.min = min;
		this.max = max;
		this.label = label;
		this.current = current;
		this.change = change;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int filled = (width - 2) * (current.getAsInt() - min) / (max - min);
		graphics.fill(getX(), getY(), getRight(), getBottom(), isHovered() ? LogicUi.EDGE_LIGHT : LogicUi.EDGE_DARK);
		graphics.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, LogicUi.PANEL_INSET);
		graphics.fill(getX() + 1, getY() + 1, getX() + 1 + filled, getBottom() - 1, LogicUi.AMBER_DIM);
		FlatButton.label(graphics, label.apply(current.getAsInt()), getX() + 4, getY() + (height - 7) / 2, width - 8, LogicUi.TEXT, false);
	}

	private void apply(double mouseX) {
		double part = Mth.clamp((mouseX - getX() - 1) / (width - 2), 0.0, 1.0);
		change.accept(min + (int) Math.round(part * (max - min)));
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		apply(event.x());
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		apply(event.x());
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, label.apply(current.getAsInt()));
	}
}

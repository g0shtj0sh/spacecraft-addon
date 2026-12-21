package fr.spacecraftsuit.client.gui;

import com.spacecraft.client.logic.LogicUi;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Bouton plat ; allumé en ambre quand il montre le choix en cours. */
class FlatButton extends AbstractButton {
	private final BooleanSupplier lit;
	private final Runnable action;
	private boolean leftAligned;

	FlatButton(int x, int y, int width, int height, Component label, BooleanSupplier lit, Runnable action) {
		super(x, y, width, height, label);
		this.lit = lit;
		this.action = action;
	}

	FlatButton alignLeft() {
		leftAligned = true;
		return this;
	}

	boolean isLit() {
		return lit.getAsBoolean();
	}

	/** Survolé à la souris, ou désigné autrement (par exemple depuis l'aperçu). */
	boolean isPointedAt() {
		return isHoveredOrFocused();
	}

	@Override
	public void onPress(InputWithModifiers input) {
		action.run();
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		frame(graphics);
		int color = !active ? LogicUi.EDGE_LIGHT : isLit() ? LogicUi.AMBER : LogicUi.TEXT;
		label(graphics, getMessage(), getX() + (leftAligned ? 4 : 2), getY() + (height - 7) / 2, width - (leftAligned ? 6 : 4), color, leftAligned);
	}

	void frame(GuiGraphicsExtractor graphics) {
		boolean on = isLit();
		int edge = on ? LogicUi.AMBER : isPointedAt() && active ? LogicUi.EDGE_LIGHT : LogicUi.EDGE_DARK;
		graphics.fill(getX(), getY(), getRight(), getBottom(), edge);
		graphics.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, on || isPointedAt() && active ? LogicUi.ROW_HOVER : LogicUi.PANEL_INSET);
	}

	/** Texte qui rétrécit plutôt que de dépasser. */
	static void label(GuiGraphicsExtractor graphics, Component text, int x, int y, int room, int color, boolean leftAligned) {
		Font font = Minecraft.getInstance().font;
		int textWidth = font.width(text);
		float scale = Math.min(1.0F, (float) room / textWidth);
		graphics.pose().pushMatrix();
		graphics.pose().translate(leftAligned ? x : x + (room - textWidth * scale) / 2.0F, y + 4 * (1.0F - scale));
		graphics.pose().scale(scale);
		graphics.text(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}

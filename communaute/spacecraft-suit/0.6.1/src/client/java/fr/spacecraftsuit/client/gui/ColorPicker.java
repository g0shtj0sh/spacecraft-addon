package fr.spacecraftsuit.client.gui;

import com.spacecraft.client.logic.LogicUi;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** Palette libre : un carré pour la nuance, une barre pour la teinte, et des couleurs toutes prêtes à côté. */
final class ColorPicker extends AbstractWidget {
	private enum Zone { SHADE, HUE, PRESET, NONE }

	/** Couleurs proposées, rangées par ligne. */
	private static final int[] PRESETS = {
		0xF4F4F0, 0xC2C6CB, 0x8A9098, 0x565B63, 0x2C2F35, 0x121316, 0x8B6B4A, 0x4E3826,
		0xFF6B6B, 0xD9302C, 0x8E1B1B, 0xFF9B45, 0xE07B1F, 0xA34E0E, 0xFFD84A, 0xC99A12,
		0xA8E05F, 0x57A639, 0x2B6328, 0x5C6B3A, 0x5FE0C0, 0x1E9C86, 0x0F5550, 0x7FD8FF,
		0x3E8EDE, 0x1F4FA3, 0x14285C, 0xB79CFF, 0x7A48C8, 0x43237A, 0xFF9AD0, 0xD13C8C
	};
	private static final int COLUMNS = 8;
	private static final int ROWS = PRESETS.length / COLUMNS;
	private static final int BAR = 9;
	private static final int GAP = 4;

	private final IntSupplier current;
	private final IntConsumer change;
	private final int shadeWidth;
	private final int cell;
	private float hue;
	private float saturation;
	private float value;
	private int known = -1;
	private Zone dragging = Zone.NONE;

	ColorPicker(int x, int y, int width, int height, IntSupplier current, IntConsumer change) {
		super(x, y, width, height, Component.translatable("spacecraft_suit.color.palette"));
		this.current = current;
		this.change = change;
		this.cell = Math.min((width * 52 / 100 - BAR) / COLUMNS, (height - 15) / ROWS);
		this.shadeWidth = width - cell * COLUMNS - BAR - 2 * GAP;
	}

	int presetsX() {
		return getRight() - cell * COLUMNS;
	}

	int presetsBottom() {
		return getY() + ROWS * cell;
	}

	/** Garde teinte et saturation en mémoire : sans cela, passer par le noir ou le gris les remettrait à zéro. */
	private void sync() {
		int color = current.getAsInt();
		if (color == known) {
			return;
		}
		known = color;
		float r = (color >> 16 & 255) / 255.0F;
		float g = (color >> 8 & 255) / 255.0F;
		float b = (color & 255) / 255.0F;
		float max = Math.max(r, Math.max(g, b));
		float range = max - Math.min(r, Math.min(g, b));
		value = max;
		saturation = max == 0.0F ? 0.0F : range / max;
		if (range > 0.0F) {
			float sector = max == r ? (g - b) / range : max == g ? 2.0F + (b - r) / range : 4.0F + (r - g) / range;
			hue = Mth.positiveModulo(sector / 6.0F, 1.0F);
		}
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		sync();
		int x = getX();
		int y = getY();
		int pure = 0xFF000000 | Mth.hsvToRgb(Math.min(hue, 0.9999F), 1.0F, 1.0F);
		graphics.fill(x, y, x + shadeWidth, y + height, LogicUi.EDGE_DARK);
		int inner = shadeWidth - 2;
		for (int i = 0; i < inner; i++) {
			graphics.fillGradient(x + 1 + i, y + 1, x + 2 + i, y + height - 1, ARGB.srgbLerp(i / (inner - 1.0F), 0xFFFFFFFF, pure), 0xFF000000);
		}
		int markX = x + 1 + Math.round(saturation * (inner - 1));
		int markY = y + 1 + Math.round((1.0F - value) * (height - 3));
		graphics.outline(markX - 2, markY - 2, 5, 5, 0xFF000000);
		graphics.outline(markX - 1, markY - 1, 3, 3, 0xFFFFFFFF);

		int barX = x + shadeWidth + GAP;
		graphics.fill(barX, y, barX + BAR, y + height, LogicUi.EDGE_DARK);
		int barHeight = height - 2;
		for (int i = 0; i < barHeight; i++) {
			graphics.fill(barX + 1, y + 1 + i, barX + BAR - 1, y + 2 + i, 0xFF000000 | Mth.hsvToRgb((float) i / barHeight, 1.0F, 1.0F));
		}
		int hueY = y + 1 + Math.round(hue * (barHeight - 1));
		graphics.outline(barX - 1, hueY - 1, BAR + 2, 3, 0xFFFFFFFF);

		int hovered = presetAt(mouseX, mouseY);
		for (int i = 0; i < PRESETS.length; i++) {
			int px = presetsX() + i % COLUMNS * cell;
			int py = y + i / COLUMNS * cell;
			int edge = PRESETS[i] == known ? 0xFFFFFFFF : i == hovered ? LogicUi.AMBER : LogicUi.EDGE_DARK;
			graphics.fill(px, py, px + cell, py + cell, edge);
			graphics.fill(px + 1, py + 1, px + cell - 1, py + cell - 1, 0xFF000000 | PRESETS[i]);
		}
	}

	private int presetAt(double mouseX, double mouseY) {
		int column = Mth.floor((mouseX - presetsX()) / cell);
		int row = Mth.floor((mouseY - getY()) / cell);
		return column >= 0 && column < COLUMNS && row >= 0 && row < ROWS ? row * COLUMNS + column : -1;
	}

	private Zone zoneAt(double mouseX, double mouseY) {
		if (mouseX < getX() + shadeWidth + GAP / 2.0) {
			return Zone.SHADE;
		}
		if (mouseX < getX() + shadeWidth + GAP * 1.5 + BAR) {
			return Zone.HUE;
		}
		return presetAt(mouseX, mouseY) >= 0 ? Zone.PRESET : Zone.NONE;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		dragging = zoneAt(event.x(), event.y());
		apply(event.x(), event.y());
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		apply(event.x(), event.y());
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		dragging = Zone.NONE;
	}

	private void apply(double mouseX, double mouseY) {
		sync();
		switch (dragging) {
			case SHADE -> {
				saturation = (float) Mth.clamp((mouseX - getX() - 1) / (shadeWidth - 3), 0.0, 1.0);
				value = 1.0F - (float) Mth.clamp((mouseY - getY() - 1) / (height - 3), 0.0, 1.0);
			}
			case HUE -> {
				hue = (float) Mth.clamp((mouseY - getY() - 1) / (height - 3), 0.0, 1.0);
				// Sur du noir ou du gris, changer de teinte ne se verrait pas.
				if (saturation < 0.05F || value < 0.05F) {
					saturation = 0.85F;
					value = Math.max(value, 0.85F);
				}
			}
			case PRESET -> {
				int preset = presetAt(mouseX, mouseY);
				if (preset >= 0) {
					change.accept(PRESETS[preset]);
				}
				return;
			}
			case NONE -> {
				return;
			}
		}
		known = Mth.hsvToRgb(Math.min(hue, 0.9999F), saturation, value) & 0xFFFFFF;
		change.accept(known);
	}

	@Override
	public void playDownSound(SoundManager sounds) {
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, getMessage());
	}
}

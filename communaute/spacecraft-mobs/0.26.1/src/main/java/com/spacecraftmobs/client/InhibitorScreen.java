package com.spacecraftmobs.client;

import com.spacecraftmobs.InhibitorMenu;
import com.spacecraftmobs.InhibitorTank;
import com.spacecraftmobs.SpaceCraftMobs;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Écran de l'inhibiteur : le fond sort de interface_inhibiteur.py (atelier), le reste est dessiné ici. */
public final class InhibitorScreen extends AbstractContainerScreen<InhibitorMenu> {
	private static final Identifier BACKGROUND = SpaceCraftMobs.id("textures/gui/inhibitor.png");
	private static final int WIDTH = 200, HEIGHT = 192;
	private static final int AMBER = 0xFFFABA34, GREEN = 0xFFC8F046, PALE = 0xFFBED4E6, RED = 0xFFE24A3A, DARK = 0xFF0E1218, DIM = 0xFF5C7084;
	private static final int BAR_X = 12, BAR_Y = 71, BAR_W = 176, BUTTON_X = 12, BUTTON_Y = 81, BUTTON_W = 176, BUTTON_H = 16;

	public InhibitorScreen(InhibitorMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
	}

	private static Component text(String key, Object... values) {
		return Component.translatable("inhibitor." + SpaceCraftMobs.MODID + "." + key, values);
	}

	private boolean over(int x, int y, int width, int height, double mouseX, double mouseY) {
		return mouseX >= leftPos + x && mouseX < leftPos + x + width && mouseY >= topPos + y && mouseY < topPos + y + height;
	}

	private boolean enabled() {
		return menu.lit() || menu.seconds() > 0;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(graphics, mouseX, mouseY, partialTick);
		graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, leftPos, topPos, 0, 0, WIDTH, HEIGHT, 256, 256);
		int x = leftPos, y = topPos, seconds = menu.seconds();
		graphics.text(font, title.getString().toUpperCase(Locale.ROOT), x + 17, y + 11, AMBER, false);

		int color = menu.lit() ? GREEN : seconds > 0 ? AMBER : System.currentTimeMillis() / 500 % 2 == 0 ? RED : 0xFFFF9284;
		graphics.text(font, text(menu.lit() ? "active" : seconds > 0 ? "off" : "empty"), x + 60, y + 27, color, false);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 60, y + 38);
		graphics.pose().scale(2, 2);
		graphics.text(font, String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60), 0, 0, menu.lit() ? 0xFFFFFFFF : seconds > 0 ? PALE : DIM, false);
		graphics.pose().popMatrix();
		graphics.text(font, text(menu.aboard() ? "zone_ship" : "zone_ground"), x + 60, y + 57, PALE, false);

		// Une barre par minute, 64 au plus.
		int bars = (seconds + 59) / 60;

		for (int i = 0; i < InhibitorTank.MAX; i++) {
			int from = BAR_X + i * BAR_W / InhibitorTank.MAX, to = BAR_X + (i + 1) * BAR_W / InhibitorTank.MAX - 1;
			graphics.fill(x + from, y + BAR_Y, x + to, y + BAR_Y + 6, i >= bars ? DARK : menu.lit() ? GREEN : 0xFF6E8A2C);
		}

		boolean on = enabled(), hovered = on && over(BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H, mouseX, mouseY);
		graphics.fill(x + BUTTON_X, y + BUTTON_Y, x + BUTTON_X + BUTTON_W, y + BUTTON_Y + BUTTON_H, !on ? 0xFF2A3440 : menu.lit() ? RED : AMBER);
		graphics.fill(x + BUTTON_X, y + BUTTON_Y, x + BUTTON_X + BUTTON_W, y + BUTTON_Y + 1, on ? 0x80FFFFFF : 0x20FFFFFF);
		graphics.fill(x + BUTTON_X, y + BUTTON_Y + BUTTON_H - 2, x + BUTTON_X + BUTTON_W, y + BUTTON_Y + BUTTON_H, 0x50000000);

		if (hovered)
			graphics.outline(x + BUTTON_X, y + BUTTON_Y, BUTTON_W, BUTTON_H, 0xFFFFFFFF);

		Component label = text(menu.lit() ? "stop" : "start");
		graphics.text(font, label, x + BUTTON_X + (BUTTON_W - font.width(label)) / 2, y + BUTTON_Y + 4, !on ? DIM : menu.lit() ? 0xFFFFF0EC : 0xFF2A1C08, false);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
	}

	@Override
	protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractTooltip(graphics, mouseX, mouseY);

		if (over(InhibitorMenu.FUEL_X, InhibitorMenu.FUEL_Y, 16, 16, mouseX, mouseY) && !menu.getSlot(0).hasItem() || over(BAR_X, BAR_Y, BAR_W, 6, mouseX, mouseY))
			graphics.setTooltipForNextFrame(font, List.of(text("fuel_help"), text("fuel_max").copy().withColor(PALE)), Optional.empty(), mouseX, mouseY);
		else if (over(60, 56, 128, 10, mouseX, mouseY))
			graphics.setTooltipForNextFrame(font, List.of(text(menu.aboard() ? "help_ship" : "help_ground")), Optional.empty(), mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() == 0 && enabled() && over(BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H, event.x(), event.y())) {
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.3f));
			return true;
		}

		return super.mouseClicked(event, doubled);
	}
}

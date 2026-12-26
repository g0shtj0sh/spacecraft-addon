package com.spacecraftmobs.client;

import com.spacecraftmobs.BenchMenu;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.compat.BenchPower;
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

/** Écran de l'établi d'arme : le fond sort de interface.py (atelier), le reste est dessiné ici. */
public final class BenchScreen extends AbstractContainerScreen<BenchMenu> {
	private static final Identifier BACKGROUND = SpaceCraftMobs.id("textures/gui/weapon_bench.png");
	private static final int WIDTH = 262, HEIGHT = 214;
	private static final int AMBER = 0xFFFABA34, GREEN = 0xFF74F46E, CYAN = 0xFF5CE0FA, PALE = 0xFFBED4E6, RED = 0xFFE24A3A, DARK = 0xFF0E1218, DIM = 0xFF5C7084;
	private static final int ROW_X = 12, ROW_Y = 25, ROW_W = 90, ROW_H = 22, ROW_STEP = 24;
	private static final int ROWS = 4, TAB_Y = 8, TAB_H = 12;
	/** Abscisse et largeur de chaque onglet, dans l'ordre de BenchMenu.Tab. */
	private static final int[][] TABS = {{103, 38}, {143, 62}, {207, 44}};
	private static final int COST_X = 163, COST_Y = 37, COST_W = 30, COST_H = 21;
	private static final int BUTTON_Y = 101, BUTTON_H = 16;
	/** Fabriquer, x5, arrêter : abscisse et largeur. */
	private static final int[][] BUTTONS = {{109, 76}, {188, 26}, {217, 33}};
	private int selected;

	public BenchScreen(BenchMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
	}

	@Override
	protected void init() {
		super.init();

		if (menu.current() >= 0)
			selected = menu.current();
	}

	private BenchMenu.Craft craft() {
		return BenchMenu.CRAFTS.get(selected);
	}

	/** Numéros, dans BenchMenu.CRAFTS, des fabrications de l'onglet. */
	private static List<Integer> crafts(BenchMenu.Tab tab) {
		return java.util.stream.IntStream.range(0, BenchMenu.CRAFTS.size()).filter(i -> BenchMenu.CRAFTS.get(i).tab() == tab).boxed().toList();
	}

	private static Component text(String key) {
		return Component.translatable("bench." + SpaceCraftMobs.MODID + "." + key);
	}

	private boolean over(int x, int y, int width, int height, double mouseX, double mouseY) {
		return mouseX >= leftPos + x && mouseX < leftPos + x + width && mouseY >= topPos + y && mouseY < topPos + y + height;
	}

	private boolean enabled(int button) {
		if (button == 2)
			return menu.current() >= 0;

		return (menu.current() < 0 || menu.current() == selected && menu.left() < BenchMenu.MAX_QUEUE) && menu.power() != BenchMenu.NO_POWER && BenchMenu.affordable(minecraft.player, craft());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(graphics, mouseX, mouseY, partialTick);
		graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, leftPos, topPos, 0, 0, WIDTH, HEIGHT, 512, 256);
		int x = leftPos, y = topPos;
		graphics.text(font, title.getString().toUpperCase(java.util.Locale.ROOT), x + 17, y + 11, AMBER, false);

		for (BenchMenu.Tab tab : BenchMenu.Tab.values())
			tab(graphics, tab, mouseX, mouseY);

		List<Integer> shown = crafts(craft().tab());

		for (int i = 0; i < ROWS; i++)
			if (i < shown.size())
				row(graphics, shown.get(i), x + ROW_X, y + ROW_Y + i * ROW_STEP, over(ROW_X, ROW_Y + i * ROW_STEP, ROW_W, ROW_H, mouseX, mouseY));
			else
				graphics.outline(x + ROW_X, y + ROW_Y + i * ROW_STEP, ROW_W, ROW_H, 0xFF16344A);

		preview(graphics, x + 109, y + 25);
		graphics.text(font, text("materials"), x + COST_X, y + 26, PALE, false);

		for (int i = 0; i < craft().costs().size(); i++)
			cost(graphics, craft().costs().get(i), x + COST_X + i % 3 * COST_W, y + COST_Y + i / 3 * COST_H);

		status(graphics, x + 109, y + 81);
		graphics.fill(x + 109, y + 92, x + 250, y + 97, DARK);
		graphics.fill(x + 109, y + 92, x + 109 + Math.round(141 * menu.progress()), y + 97, menu.power() == BenchMenu.NO_POWER ? RED : CYAN);
		button(graphics, 0, text("craft"), AMBER, mouseX, mouseY);
		button(graphics, 1, Component.literal("x5"), AMBER, mouseX, mouseY);
		button(graphics, 2, text("stop"), RED, mouseX, mouseY);
	}

	/** Ligne d'état, avec à droite la durée d'une pièce, ou le temps qu'il lui reste. */
	private void status(GuiGraphicsExtractor graphics, int x, int y) {
		boolean running = menu.current() >= 0;
		boolean ready = BenchMenu.affordable(minecraft.player, craft());

		if (menu.power() == BenchMenu.NO_POWER || menu.power() == BenchMenu.LOW_POWER) {
			boolean none = menu.power() == BenchMenu.NO_POWER;
			int color = none ? System.currentTimeMillis() / 500 % 2 == 0 ? RED : 0xFFFF9284 : AMBER;
			bolt(graphics, x, y, color);
			graphics.text(font, text(none ? "no_power" : "low_power"), x + 9, y, color, false);
		} else {
			Component state = running ? Component.translatable("bench.spacecraft_mobs.running", text(BenchMenu.CRAFTS.get(menu.current()).name()), menu.left())
					: text(ready ? "ready" : "missing");
			graphics.text(font, state, x, y, running ? CYAN : ready ? GREEN : AMBER, false);
		}

		int ticks = running ? Math.round(BenchMenu.CRAFTS.get(menu.current()).ticks() * (1 - menu.progress())) : craft().ticks();
		Component time = Component.translatable("bench.spacecraft_mobs.seconds", (ticks + 19) / 20);
		graphics.text(font, time, x + 141 - font.width(time), y, running ? CYAN : PALE, false);
	}

	/** Petit éclair de 6 x 8. */
	private static void bolt(GuiGraphicsExtractor graphics, int x, int y, int color) {
		graphics.fill(x + 3, y, x + 5, y + 1, color);
		graphics.fill(x + 2, y + 1, x + 4, y + 2, color);
		graphics.fill(x + 1, y + 2, x + 3, y + 3, color);
		graphics.fill(x, y + 3, x + 6, y + 4, color);
		graphics.fill(x + 3, y + 4, x + 5, y + 5, color);
		graphics.fill(x + 2, y + 5, x + 4, y + 6, color);
		graphics.fill(x + 1, y + 6, x + 3, y + 7, color);
	}

	/** L'onglet dont une fabrication est en cours garde un trait cyan, même quand on en regarde un autre. */
	private void tab(GuiGraphicsExtractor graphics, BenchMenu.Tab tab, int mouseX, int mouseY) {
		int[] place = TABS[tab.ordinal()];
		int x = leftPos + place[0], y = topPos + TAB_Y;
		boolean chosen = craft().tab() == tab;
		boolean hovered = over(place[0], TAB_Y, place[1], TAB_H, mouseX, mouseY);
		Component label = text("tab_" + tab.name().toLowerCase(java.util.Locale.ROOT));
		graphics.fill(x, y, x + place[1], y + TAB_H, chosen ? RED : hovered ? 0xFF1D4A66 : 0xFF11283A);

		if (!chosen)
			graphics.outline(x, y, place[1], TAB_H, hovered ? CYAN : 0xFF1C4664);

		if (menu.current() >= 0 && BenchMenu.CRAFTS.get(menu.current()).tab() == tab)
			graphics.fill(x, y + TAB_H - 1, x + place[1], y + TAB_H, CYAN);

		graphics.text(font, label, x + (place[1] - font.width(label) + 1) / 2, y + 2, chosen ? 0xFFFFF0EC : PALE, false);
	}

	private void row(GuiGraphicsExtractor graphics, int index, int x, int y, boolean hovered) {
		boolean chosen = index == selected;
		BenchMenu.Craft craft = BenchMenu.CRAFTS.get(index);
		graphics.fill(x, y, x + ROW_W, y + ROW_H, chosen ? 0xFF1D4A66 : hovered ? 0xFF17384E : 0xFF11283A);
		graphics.fill(x, y, x + 2, y + ROW_H, BenchMenu.affordable(minecraft.player, craft) ? GREEN : DIM);

		if (chosen)
			graphics.outline(x, y, ROW_W, ROW_H, CYAN);

		graphics.fakeItem(craft.stack(), x + 5, y + 3);

		// un nom trop long passe sur deux lignes
		var lines = font.split(text(craft.name()), ROW_W - 26);

		for (int i = 0; i < Math.min(2, lines.size()); i++)
			graphics.text(font, lines.get(i), x + 24, y + (lines.size() > 1 ? 2 + 9 * i : 7), chosen ? 0xFFFFFFFF : PALE, false);

		if (index == menu.current())
			graphics.fill(x + 2, y + ROW_H - 2, x + 2 + Math.round((ROW_W - 2) * menu.progress()), y + ROW_H, CYAN);
	}

	/** Hologramme de l'objet choisi, avec une ligne de balayage. */
	private void preview(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 1, y + 1);
		graphics.pose().scale(3, 3);
		graphics.fakeItem(craft().stack(), 0, 0);
		graphics.pose().popMatrix();

		if (menu.power() == BenchMenu.NO_POWER) {
			graphics.fill(x, y, x + 50, y + 50, 0xB00E1218);
			return;
		}

		int scan = (int)(System.currentTimeMillis() / 45 % 50);
		graphics.fill(x, y + scan, x + 50, y + scan + 1, 0x905CE0FA);
	}

	private void cost(GuiGraphicsExtractor graphics, BenchMenu.Cost cost, int x, int y) {
		int owned = BenchMenu.count(minecraft.player, cost.item());
		boolean enough = owned >= cost.count();
		graphics.fill(x, y, x + COST_W - 2, y + COST_H - 2, 0xFF11283A);
		graphics.fill(x, y + COST_H - 3, x + COST_W - 2, y + COST_H - 2, enough ? GREEN : RED);
		graphics.fakeItem(new net.minecraft.world.item.ItemStack(cost.item()), x, y);
		String count = Integer.toString(cost.count());
		graphics.text(font, count, x + 28 - font.width(count), y + 5, enough ? GREEN : RED, false);
	}

	private void button(GuiGraphicsExtractor graphics, int index, Component label, int color, int mouseX, int mouseY) {
		int x = leftPos + BUTTONS[index][0], y = topPos + BUTTON_Y, width = BUTTONS[index][1];
		boolean on = enabled(index);
		boolean hovered = on && over(BUTTONS[index][0], BUTTON_Y, width, BUTTON_H, mouseX, mouseY);
		graphics.fill(x, y, x + width, y + BUTTON_H, on ? color : 0xFF2A3440);
		graphics.fill(x, y, x + width, y + 1, on ? 0x80FFFFFF : 0x20FFFFFF);
		graphics.fill(x, y + BUTTON_H - 2, x + width, y + BUTTON_H, 0x50000000);

		if (hovered)
			graphics.outline(x, y, width, BUTTON_H, 0xFFFFFFFF);

		graphics.text(font, label, x + (width - font.width(label)) / 2, y + 4, !on ? DIM : index == 2 ? 0xFFFFF0EC : 0xFF2A1C08, false);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
	}

	@Override
	protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractTooltip(graphics, mouseX, mouseY);

		for (int i = 0; i < craft().costs().size(); i++) {
			BenchMenu.Cost cost = craft().costs().get(i);

			if (over(COST_X + i % 3 * COST_W, COST_Y + i / 3 * COST_H, COST_W - 2, COST_H - 2, mouseX, mouseY)) {
				int owned = BenchMenu.count(minecraft.player, cost.item());
				graphics.setTooltipForNextFrame(font, List.of(new net.minecraft.world.item.ItemStack(cost.item()).getHoverName(),
						Component.translatable("bench.spacecraft_mobs.owned", owned, cost.count()).withColor(owned >= cost.count() ? GREEN : RED)), java.util.Optional.empty(), mouseX, mouseY);
			}
		}

		if (over(109, 79, 141, 19, mouseX, mouseY))
			graphics.setTooltipForNextFrame(font, List.of(Component.translatable("bench.spacecraft_mobs.consumption", Math.round(BenchPower.WORKING * 1000)),
					text("power_help").copy().withColor(menu.power() == BenchMenu.NO_POWER ? RED : PALE)), java.util.Optional.empty(), mouseX, mouseY);

		if (over(109, 25, 50, 50, mouseX, mouseY))
			graphics.setTooltipForNextFrame(font, craft().stack(), mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() == 0) {
			for (BenchMenu.Tab tab : BenchMenu.Tab.values())
				if (over(TABS[tab.ordinal()][0], TAB_Y, TABS[tab.ordinal()][1], TAB_H, event.x(), event.y())) {
					if (craft().tab() != tab)
						selected = crafts(tab).contains(menu.current()) ? menu.current() : crafts(tab).getFirst();

					return click();
				}

			List<Integer> shown = crafts(craft().tab());

			for (int i = 0; i < shown.size(); i++)
				if (over(ROW_X, ROW_Y + i * ROW_STEP, ROW_W, ROW_H, event.x(), event.y())) {
					selected = shown.get(i);
					return click();
				}

			for (int i = 0; i < BUTTONS.length; i++)
				if (enabled(i) && over(BUTTONS[i][0], BUTTON_Y, BUTTONS[i][1], BUTTON_H, event.x(), event.y())) {
					minecraft.gameMode.handleInventoryButtonClick(menu.containerId, i == 2 ? BenchMenu.STOP : selected + i * BenchMenu.FIVE);
					return click();
				}
		}

		return super.mouseClicked(event, doubled);
	}

	private boolean click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.3f));
		return true;
	}
}

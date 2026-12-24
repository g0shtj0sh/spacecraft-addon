package fr.spaceguide;

import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** À gauche la scène et son explication, à droite la fiche du bloc. */
final class GuideScreen extends Screen {
	private static final int CAPTION = 58;
	private final Guide guide;
	private final @Nullable Screen parent;
	private final Map<Item, Integer> parts = new LinkedHashMap<>();
	private final float buildSeconds;
	/** Où ça se fabrique : le titre de la liste des pièces. */
	private final String made;
	double time;
	private long last = System.nanoTime();
	private boolean paused;
	private float yaw, pitch = 0.5F, zoom = 1.0F;
	private boolean turning;
	private int scroll, content;
	// Découpage de l'écran, recalculé à chaque image.
	private int panelX, panelY, left, top, sceneW, sceneH, sideX, sideW, bottom;

	GuideScreen(Guide guide, @Nullable Screen parent) {
		super(guide.name());
		this.guide = guide;
		this.parent = parent;
		yaw = guide.view;
		ConstructionDefinition definition = ConstructionDefinitions.get(guide.block);
		if (definition != null) {
			for (ConstructionDefinition.ComponentGroup group : definition.groups()) {
				parts.merge(group.item(), group.count(), Integer::sum);
			}
		}
		if (definition != null) {
			made = "parts";
			buildSeconds = definition.buildSeconds();
		} else {
			Recipes recipe = Recipes.of(guide.item);
			parts.putAll(recipe.parts());
			made = "made." + (recipe.where().isEmpty() ? "table" : recipe.where());
			buildSeconds = (float) recipe.seconds();
		}
	}

	Guide guide() {
		return guide;
	}

	/** Va à un instant précis et s'y arrête (pour les tests et les captures). */
	void freeze(double at) {
		time = at;
		paused = true;
	}

	private void layout() {
		int margin = Math.max(6, width / 60);
		panelX = margin;
		panelY = margin;
		left = margin + 9;
		top = margin + Ui.HEADER;
		bottom = height - margin - 8;
		sideW = Math.clamp(width * 32 / 100, 128, 240);
		sideX = width - left - sideW;
		sceneW = sideX - left - 10;
		sceneH = bottom - top - CAPTION - 32;
	}

	private void go(int step) {
		time = guide.steps.get(Math.clamp(step, 0, guide.steps.size() - 1)).start();
		paused = false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		layout();
		long now = System.nanoTime();
		double dt = Math.min(0.1, (now - last) / 1.0E9);
		last = now;
		if (!paused) {
			time = Math.min(guide.length(), time + dt);
		}
		int step = guide.stepAt(time);
		// La scène
		Ui.window(g, font, panelX, panelY, width - panelX * 2, height - panelY * 2, title.getString(), tr("step", step + 1, guide.steps.size()));
		Ui.well(g, left, top, sceneW, sceneH);
		g.fillGradient(left, top, left + sceneW, top + sceneH, 0xFF10141D, guide.space ? 0xFF0B0D16 : 0xFF222A38);
		if (guide.space) {
			for (int i = 0; i < 90; i++) {
				int h = i * 7919 + 13;
				int x = left + 3 + Math.floorMod(h * 31, sceneW - 6), y = top + 3 + Math.floorMod(h * 17 + i * i, sceneH - 6);
				g.fill(x, y, x + 1, y + 1, i % 5 == 0 ? 0xFFDDE6FF : 0x80AEB9D6);
			}
		}
		float sway = turning ? 0.0F : (float) Math.sin(time * 0.35) * 0.08F;
		((fr.spaceguide.mixin.GuiGraphicsAccessor) g).spaceguide$state().addPicturesInPictureState(
			new GuideView(left, top, left + sceneW, top + sceneH, guide, time, yaw + sway, pitch, zoom, null));
		caption(g, step);
		timeline(g, step, mouseX, mouseY);
		side(g, step, mouseX, mouseY);
	}

	private void caption(GuiGraphicsExtractor g, int step) {
		Guide.Step shown = guide.steps.get(step);
		int y = top + sceneH + 6;
		Ui.well(g, left, y, sceneW, CAPTION);
		g.text(font, (step + 1) + ". " + shown.title(), left + 6, y + 5, Ui.AMBER, false);
		int line = y + 18;
		for (FormattedCharSequence text : font.split(Component.literal(shown.text()), sceneW - 12)) {
			if (line > y + CAPTION - 9) {
				break;
			}
			g.text(font, text, left + 6, line, Ui.TEXT, false);
			line += 10;
		}
	}

	int[] buttons() {
		int w = (sceneW - 12) / 4;
		int y = bottom - Ui.BUTTON;
		return new int[] {left, left + w + 4, left + (w + 4) * 2, left + (w + 4) * 3, y, w};
	}

	private void timeline(GuiGraphicsExtractor g, int step, int mouseX, int mouseY) {
		int y = bottom - 21;
		for (int i = 0; i < guide.steps.size(); i++) {
			Guide.Step s = guide.steps.get(i);
			int x0 = left + (int) (sceneW * s.start() / guide.length()), x1 = left + (int) (sceneW * (s.start() + s.length()) / guide.length()) - 2;
			boolean hover = Ui.inside(mouseX, mouseY, x0, y - 3, x1 - x0, 9);
			g.fill(x0, y, x1, y + 3, hover ? Ui.EDGE : Ui.DARK);
			if (time > s.start()) {
				g.fill(x0, y, Math.min(x1, x0 + (int) ((x1 - x0) * Math.min(1.0, (time - s.start()) / s.length()))), y + 3, Ui.AMBER);
			}
		}
		int[] b = buttons();
		boolean over = time >= guide.length();
		Ui.button(g, font, tr("previous"), b[0], b[4], b[5], mouseX, mouseY);
		Ui.button(g, font, tr(over ? "again" : paused ? "play" : "pause"), b[1], b[4], b[5], mouseX, mouseY);
		Ui.button(g, font, tr("next"), b[2], b[4], b[5], mouseX, mouseY);
		Ui.button(g, font, tr("all"), b[3], b[4], b[5], mouseX, mouseY);
	}

	private static String tr(String key, Object... args) {
		return Component.translatable("gui.spaceguide." + key, args).getString();
	}

	private void side(GuiGraphicsExtractor g, int step, int mouseX, int mouseY) {
		g.enableScissor(sideX - 1, top - 2, sideX + sideW + 1, bottom + 1);
		boolean bar = content > bottom - top, over = Ui.inside(mouseX, mouseY, sideX, top, sideW, bottom - top);
		int x = sideX, w = sideW - (bar ? 6 : 0), y = top + 1 - scroll;
		y = heading(g, tr("steps"), x, y, w);
		stepsY = y;
		Ui.well(g, x, y, w, guide.steps.size() * Ui.ROW);
		for (int i = 0; i < guide.steps.size(); i++) {
			Ui.row(g, x, y, w, Ui.ROW, i, i == step, over && Ui.inside(mouseX, mouseY, x, y, w, Ui.ROW));
			LogicUi.text(g, font, (i + 1) + ". " + guide.steps.get(i).title(), x + 3, y + 2, w - 6, Ui.TEXT, i == step, mouseX, mouseY);
			y += Ui.ROW;
		}
		y += 7;
		if (!guide.facts.isEmpty()) {
			y = heading(g, tr("facts"), x, y, w);
			for (String fact : guide.facts) {
				g.text(font, "•", x + 1, y, Ui.AMBER, false);
				for (FormattedCharSequence line : font.split(Component.literal(fact), w - 8)) {
					g.text(font, line, x + 8, y, Ui.TEXT, false);
					y += 10;
				}
			}
			y += 6;
		}
		if (!parts.isEmpty()) {
			y = heading(g, tr(made, buildSeconds == Math.rint(buildSeconds) ? String.valueOf(Math.round(buildSeconds)) : String.valueOf(buildSeconds).replace('.', ',')), x, y, w);
			y = icons(g, x, y, w, mouseX, mouseY, parts);
		}
		if (!guide.see.isEmpty()) {
			y = heading(g, tr("see"), x, y, w);
			seeY = y;
			Ui.well(g, x, y, w, guide.see.size() * 18);
			for (int i = 0; i < guide.see.size(); i++) {
				ItemStack stack = new ItemStack(guide.see.get(i));
				Ui.row(g, x, y, w, 18, i, false, over && Ui.inside(mouseX, mouseY, x, y, w, 18));
				g.item(stack, x + 2, y + 1);
				LogicUi.text(g, font, Component.translatable(stack.getItem().getDescriptionId()).getString(), x + 22, y + 5, w - 25, Ui.TEXT, false, mouseX, mouseY);
				y += 18;
			}
		} else {
			seeY = Integer.MAX_VALUE;
		}
		g.disableScissor();
		content = y + scroll - top + 1;
		scroll = Math.clamp(scroll, 0, Math.max(0, content - (bottom - top)));
		LogicUi.scrollbar(g, sideX + sideW - 2, top, bottom - top, scroll, bottom - top, content);
	}

	private int stepsY, seeY;

	private int heading(GuiGraphicsExtractor g, String text, int x, int y, int w) {
		g.text(font, LogicUi.trim(font, text, w), x, y, Ui.DIM, false);
		g.fill(x, y + 9, x + w, y + 10, Ui.AMBER_DIM);
		return y + 13;
	}

	private int icons(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, Map<Item, Integer> items) {
		int across = Math.max(1, w / 26), i = 0;
		int tall = (items.size() + across - 1) / across * 20;
		Ui.well(g, x, y, w, tall);
		for (Map.Entry<Item, Integer> entry : items.entrySet()) {
			int ix = x + 3 + (i % across) * 26, iy = y + 2 + (i / across) * 20;
			ItemStack stack = new ItemStack(entry.getKey());
			g.item(stack, ix, iy);
			g.itemDecorations(font, stack, ix, iy, String.valueOf(entry.getValue()));
			if (Ui.inside(mouseX, mouseY, ix, iy, 18, 18)) {
				g.setTooltipForNextFrame(Component.literal(entry.getValue() + " × ").append(stack.getHoverName()), mouseX, mouseY);
			}
			i++;
		}
		return y + tall + 7;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() != 0) {
			return super.mouseClicked(event, doubled);
		}
		double mx = event.x(), my = event.y();
		int[] b = buttons();
		int step = guide.stepAt(time);
		for (int i = 0; i < 4; i++) {
			if (Ui.inside(mx, my, b[i], b[4], b[5], Ui.BUTTON)) {
				Ui.click();
				switch (i) {
					case 0 -> go(time - guide.steps.get(step).start() > 1.5 ? step : step - 1);
					case 1 -> toggle();
					case 2 -> next(step);
					default -> minecraft.gui.setScreen(new GuideListScreen(this));
				}
				return true;
			}
		}
		for (int i = 0; i < guide.steps.size(); i++) {
			Guide.Step s = guide.steps.get(i);
			int x0 = left + (int) (sceneW * s.start() / guide.length()), w = (int) (sceneW * s.length() / guide.length()) - 2;
			if (Ui.inside(mx, my, x0, bottom - 24, w, 9)) {
				go(i);
				return true;
			}
		}
		if (Ui.inside(mx, my, sideX, top, sideW, bottom - top)) {
			int row = (int) Math.floor((my - stepsY) / Ui.ROW);
			if (row >= 0 && row < guide.steps.size()) {
				Ui.click();
				go(row);
			} else if (my >= seeY && (my - seeY) / 18 < guide.see.size()) {
				Ui.click();
				minecraft.gui.setScreen(new GuideScreen(Guides.of(guide.see.get((int) ((my - seeY) / 18))), parent));
			}
			return true;
		}
		if (Ui.inside(mx, my, left, top, sceneW, sceneH)) {
			turning = true;
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	private void toggle() {
		if (time >= guide.length()) {
			go(0);
		} else {
			paused = !paused;
		}
	}

	private void next(int step) {
		if (step < guide.steps.size() - 1) {
			go(step + 1);
		} else {
			time = guide.length();
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		turning = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (turning) {
			yaw += (float) dx * 0.012F;
			pitch = Math.clamp(pitch + (float) dy * 0.01F, 0.05F, 1.45F);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		if (mouseX >= sideX) {
			scroll = Math.clamp(scroll - (int) (dy * 14), 0, Math.max(0, content - (bottom - top)));
		} else {
			zoom = Math.clamp(zoom * (dy > 0 ? 1.1F : 0.9F), 0.6F, 3.0F);
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int step = guide.stepAt(time);
		switch (event.key()) {
			case 262 -> next(step);
			case 263 -> go(time - guide.steps.get(step).start() > 1.5 ? step : step - 1);
			case 32 -> toggle();
			default -> {
				return super.keyPressed(event);
			}
		}
		return true;
	}

	/** Échap ramène à l'inventaire d'où l'on vient. */
	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Comme les menus GPS et Groupe : le monde reste net derrière. */
	@Override
	public boolean isInGameUi() {
		return true;
	}
}

package fr.spacedeco.client;

import com.spacecraft.client.construction.ConstructionClient;
import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.content.item.ConstructionSelection;
import com.spacecraft.content.item.ConstructionShortcuts;
import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.ship.physics.BlockMass;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.network.payload.ConstructionShortcutPayload;
import com.spacecraft.core.MassFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Tous les modèles d'une même famille, ouverts au clic droit depuis la palette de SpaceCraft. Celui qu'on regarde a sa fiche à droite. */
public abstract class ChoiceScreen extends Screen {
	/** Les mêmes couleurs que la palette de l'outil de construction : gris acier et ambre. */
	private static final int PANEL = 0xF02B3036, INSET = 0xFF22262B, EDGE = 0xFF59616B, AMBER = 0xFFFFB000, DIM = 0xFF7A5A12, TILE = 0xFF181B1F, TILE_EDGE = 0xFF434A53, TILE_HOT = 0xFF383E46;
	private static final int TEXT = 0xFFE6EAEE, SOFT = 0xFF8D97A1, WARN = 0xFFE0674F, VEIL = 0xB0181B1F, CHOSEN = 0xFFC9D1D9;
	private static final int GAP = 6, PAD = 8, HEAD = 15, SLOT = 20;
	/** La place de l'image dans la fiche. */
	protected static final int IMAGE_W = 96, IMAGE_H = 72;

	private static final class Press {
		final Block block;
		final int from;
		final double x, y;
		boolean dragging;

		Press(Block block, int from, double x, double y) {
			this.block = block;
			this.from = from;
			this.x = x;
			this.y = y;
		}

		void track(double mx, double my) {
			dragging |= Math.abs(mx - x) + Math.abs(my - y) > 3;
		}
	}

	private final Screen palette;
	private final InteractionHand hand;
	/** Les modèles, ligne par ligne ; null laisse une case vide. */
	private final List<? extends @Nullable Block> blocks;
	private final int columns, tileW, tileH, body, tall;
	private final Set<Integer> held = new HashSet<>();
	private int x, y, w;
	private @Nullable Press press;
	private @Nullable Block hovered, shown;
	private long shownSince = Util.getMillis();

	protected ChoiceScreen(Component title, Screen palette, InteractionHand hand, List<? extends @Nullable Block> blocks, int columns, int tileW, int tileH, Block first) {
		super(title);
		this.palette = palette;
		this.hand = hand;
		this.blocks = blocks;
		this.columns = columns;
		this.tileW = tileW;
		this.tileH = tileH;
		this.shown = first;
		body = tileH * ((blocks.size() + columns - 1) / columns);
		tall = HEAD + 4 + body + 4 + 22 + 4 + SLOT + 3 + 9 + 5;
	}

	/** L'image d'un modèle ; {@code moving} s'il est sous la souris ou dans la fiche. */
	protected abstract void picture(GuiGraphicsExtractor graphics, Block block, int x, int y, int width, int height, boolean moving);

	/** Le modèle pris devient celui que la palette montre. */
	protected abstract void chosen(Block block);

	/** Depuis quand le modèle de la fiche est regardé, en millisecondes. */
	protected final int watched() {
		return (int) (Util.getMillis() - shownSince);
	}

	@Override
	protected void init() {
		w = Math.min(width - 6, PAD * 2 + tileW * columns + GAP + IMAGE_W + 42);
		x = (width - w) / 2;
		y = Math.max(2, (height - tall) / 2);
	}

	private @Nullable Block selected() {
		return minecraft.player == null ? null : ConstructionToolItem.selectedBlock(minecraft.player.getItemInHand(hand));
	}

	// ---------------------------------------------------------------- où est la souris

	private int top() {
		return y + HEAD + 4;
	}

	private int gridX() {
		return x + PAD;
	}

	private int detailX() {
		return gridX() + tileW * columns + GAP;
	}

	private int barX() {
		return x + PAD;
	}

	private int barY() {
		return top() + body + 4 + 22 + 4;
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private @Nullable Block blockAt(double mx, double my) {
		if (!in(mx, my, gridX(), top(), tileW * columns, body)) {
			return null;
		}
		int index = (int) (my - top()) / tileH * columns + (int) (mx - gridX()) / tileW;
		return index < blocks.size() ? blocks.get(index) : null;
	}

	/** Le milieu de la vignette d'un modèle, pour l'essai automatique. */
	public double @Nullable [] cellCenter(Block block) {
		int index = blocks.indexOf(block);
		return index < 0 ? null : new double[] {gridX() + (index % columns + 0.5) * tileW, top() + (index / columns + 0.5) * tileH};
	}

	private int slotAt(double mx, double my) {
		return in(mx, my, barX(), barY(), SLOT * ConstructionShortcuts.SLOTS, SLOT) ? (int) (mx - barX()) / SLOT : -1;
	}

	// ---------------------------------------------------------------- dessin

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
		super.extractRenderState(g, mx, my, partial);
		if (press != null) {
			press.track(mx, my);
		}
		boolean dragging = press != null && press.dragging;
		hovered = dragging ? null : blockAt(mx, my);
		if (hovered != null && hovered != shown) {
			shown = hovered;
			shownSince = Util.getMillis();
		}
		g.fill(x, y, x + w, y + tall, PANEL);
		g.outline(x, y, w, tall, EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + HEAD - 1, INSET);
		g.fill(x + 1, y + HEAD - 1, x + w - 1, y + HEAD, DIM);
		g.fill(x + 1, y + 1, x + 4, y + HEAD - 1, AMBER);
		g.text(font, title, x + 9, y + 4, AMBER, false);
		grid(g);
		if (shown != null) {
			description(g, shown);
		}
		// Sur un tout petit écran, la fiche de droite n'a pas la place.
		if (shown != null && x + w - PAD - detailX() >= IMAGE_W + 2) {
			detail(g, shown);
		}
		bar(g, mx, my, dragging);
		if (dragging) {
			g.item(new ItemStack(press.block), mx - 8, my - 8);
		}
	}

	private void grid(GuiGraphicsExtractor g) {
		Block selected = selected();
		g.fill(gridX() - 1, top() - 1, gridX() + tileW * columns, top() + body, INSET);
		for (int i = 0; i < blocks.size(); i++) {
			Block block = blocks.get(i);
			int tx = gridX() + i % columns * tileW, ty = top() + i / columns * tileH;
			g.fill(tx, ty, tx + tileW - 1, ty + tileH - 1, block != null && block == hovered ? TILE_HOT : TILE);
			if (block != null) {
				picture(g, block, tx, ty, tileW - 1, tileH - 1, block == hovered);
			}
			if (block != null && (block == selected || block == hovered)) {
				g.outline(tx, ty, tileW - 1, tileH - 1, block == selected ? AMBER : CHOSEN);
			}
		}
	}

	private void detail(GuiGraphicsExtractor g, Block block) {
		int dx = detailX(), dw = x + w - PAD - dx, dy = top();
		g.fill(dx, dy - 1, dx + dw, dy + body, INSET);
		g.outline(dx, dy - 1, dw, body + 1, EDGE);
		picture(g, block, dx + (dw - IMAGE_W) / 2, dy + 1, IMAGE_W, IMAGE_H, true);
		int ty = dy + IMAGE_H + 3;
		List<FormattedCharSequence> name = font.split(block.getName(), dw - 8);
		for (int i = 0; i < Math.min(2, name.size()); i++) {
			g.text(font, name.get(i), dx + 5, ty, AMBER, false);
			ty += 10;
		}
		ConstructionDefinition def = ConstructionDefinitions.get(block);
		if (def != null) {
			ty = dy + IMAGE_H + 24;
			List<Item> seen = new ArrayList<>();
			for (int i = 0; i < def.unitCount(); i++) {
				if (!seen.contains(def.unit(i))) {
					seen.add(def.unit(i));
				}
			}
			for (int i = 0; i < seen.size(); i++) {
				ItemStack stack = new ItemStack(seen.get(i), Math.min(99, def.totalOf(seen.get(i))));
				g.item(stack, dx + 4 + i * 18, ty);
				g.itemDecorations(font, stack, dx + 4 + i * 18, ty);
			}
			g.text(font, Component.translatable("gui.spacedeco.styles.weld", String.format(Locale.ROOT, "%.0f", def.buildSeconds())), dx + 5, ty + 21, SOFT, false);
			g.text(font, Component.translatable("gui.spacedeco.styles.mass", MassFormat.kilograms(BlockMass.whole(block))), dx + 5, ty + 31, SOFT, false);
		}
	}

	private void description(GuiGraphicsExtractor g, Block block) {
		List<FormattedText> lines = font.getSplitter().splitLines(Component.translatable(ConstructionDefinitions.descriptionKey(block)), w - PAD * 2, Style.EMPTY);
		for (int i = 0; i < Math.min(2, lines.size()); i++) {
			g.text(font, lines.get(i).getString(), x + PAD, top() + body + 5 + i * 10, TEXT, false);
		}
	}

	private void bar(GuiGraphicsExtractor g, int mx, int my, boolean dragging) {
		if (minecraft.player == null) {
			return;
		}
		Inventory inventory = minecraft.player.getInventory();
		int by = barY(), hot = slotAt(mx, my);
		g.fill(x + 1, by - 3, x + w - 1, by - 2, DIM);
		g.text(font, Component.translatable("gui.spacedeco.styles.bar"), barX() + SLOT * ConstructionShortcuts.SLOTS + GAP, by + 6, SOFT, false);
		for (int slot = 0; slot < ConstructionShortcuts.SLOTS; slot++) {
			int sx = barX() + slot * SLOT;
			ItemStack stack = inventory.getItem(slot);
			boolean shortcut = ConstructionShortcuts.isShortcut(stack);
			g.fill(sx, by, sx + SLOT - 1, by + SLOT - 1, slot == hot ? TILE_HOT : TILE);
			g.outline(sx, by, SLOT - 1, SLOT - 1, dragging && slot == hot ? AMBER : slot == inventory.getSelectedSlot() ? CHOSEN : TILE_EDGE);
			if (!stack.isEmpty() && !(dragging && press.from == slot)) {
				g.item(stack, sx + 1, by + 1);
				g.itemDecorations(font, stack, sx + 1, by + 1);
				if (!shortcut) {
					g.fill(sx + 1, by + 1, sx + SLOT - 2, by + SLOT - 2, VEIL);
				}
			}
		}
		boolean need = !minecraft.player.hasInfiniteMaterials() && !ConstructionShortcuts.hasRealTool(minecraft.player);
		g.text(font, Component.translatable(need ? "gui.spacedeco.styles.need" : "gui.spacedeco.styles.hint"), x + PAD, by + SLOT + 3, need ? WARN : SOFT, false);
	}

	// ---------------------------------------------------------------- gestes

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int slot = slotAt(event.x(), event.y());
		if (event.button() == 1 && slot >= 0) {
			if (shortcut(slot) != null) {
				ConstructionClient.sendShortcut(ConstructionShortcutPayload.remove(slot));
			}
			return true;
		}
		if (event.button() == 1) {
			click();
			onClose();
			return true;
		}
		if (event.button() == 0) {
			Block block = slot >= 0 ? shortcut(slot) : blockAt(event.x(), event.y());
			if (block != null) {
				press = new Press(block, slot, event.x(), event.y());
			}
			if (block != null || slot >= 0) {
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		Press done = press;
		if (done == null || event.button() != 0) {
			return super.mouseReleased(event);
		}
		press = null;
		done.track(event.x(), event.y());
		int slot = slotAt(event.x(), event.y());
		if (!done.dragging) {
			if (done.from < 0) {
				select(done.block);
			}
		} else if (done.from < 0) {
			if (slot >= 0) {
				create(slot, done.block);
			}
		} else if (slot < 0) {
			ConstructionClient.sendShortcut(ConstructionShortcutPayload.remove(done.from));
		} else if (slot != done.from) {
			ConstructionClient.sendShortcut(ConstructionShortcutPayload.move(done.from, slot));
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (ModKeyMappings.CONSTRUCTION_PALETTE.matches(event)) {
			minecraft.gui.setScreen(null);
			return true;
		}
		boolean repeat = !held.add(event.key());
		for (int slot = 0; slot < ConstructionShortcuts.SLOTS; slot++) {
			if (minecraft.options.keyHotbarSlots[slot].matches(event)) {
				if (!repeat && hovered != null && press == null) {
					create(slot, hovered);
				}
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		held.remove(event.key());
		return super.keyReleased(event);
	}

	private @Nullable Block shortcut(int slot) {
		ItemStack stack = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(slot);
		return ConstructionShortcuts.isShortcut(stack) ? ConstructionToolItem.selectedBlock(stack) : null;
	}

	private void create(int slot, Block block) {
		if (shortcut(slot) != block) {
			ConstructionClient.sendShortcut(ConstructionShortcutPayload.create(slot, BuiltInRegistries.BLOCK.getKey(block)));
		}
	}

	private void select(Block block) {
		ConstructionSelection carried = ConstructionToolItem.carried(
			minecraft.player == null ? null : ConstructionToolItem.selection(minecraft.player.getItemInHand(hand)), block);
		ConstructionClient.select(hand, block, carried.facing(), carried.orientation());
		chosen(block);
		click();
		minecraft.gui.setScreen(null);
	}

	/** Échap ou clic droit : retour à la palette. */
	@Override
	public void onClose() {
		minecraft.gui.setScreen(palette);
	}

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

package fr.sctoolui;

import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.construction.ConstructionClient;
import com.spacecraft.content.block.power.BatteryBlock;
import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.core.MassFormat;
import com.spacecraft.core.PowerFormat;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.content.item.ConstructionSelection;
import com.spacecraft.content.item.ConstructionShortcuts;
import com.spacecraft.grid.power.PowerRatings;
import com.spacecraft.network.payload.ConstructionShortcutPayload;
import com.spacecraft.ship.physics.BlockMass;
import fr.sctoolui.mixin.GuiGraphicsAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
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

/** Le menu de l'outil de construction : les catégories à gauche, les blocs au milieu, la fiche du bloc à droite, la barre en bas. */
public final class PaletteScreen extends Screen {
	/** Les couleurs des menus de SpaceCraft : gris acier et ambre. */
	private static final int PANEL = 0xF02B3036, INSET = 0xFF22262B, EDGE = 0xFF59616B, AMBER = 0xFFFFB000, DIM = 0xFF7A5A12, TILE = 0xFF181B1F, TILE_EDGE = 0xFF434A53, TILE_HOT = 0xFF383E46;
	private static final int TEXT = 0xFFE6EAEE, SOFT = 0xFF8D97A1, CHOSEN = 0xFFC9D1D9, VEIL = 0xB0181B1F, FORMS = 0xFF2C2A22, CYAN = 0xFF6FD3E8;
	private static final int RED = 0xFFFF5B4A, RED_ROW = 0x38FF3B28;
	private static final int PAD = 8, GAP = 6, HEAD = 16, SLOT = 20, BAR = 5, LINE = 10, FOOT = 4 + LINE * 2 + 5 + SLOT + 6;

	/** Une ligne de la grille ; celles des formes d'un groupe déplié ont un autre fond. */
	private record Row(List<Block> blocks, boolean forms) {
	}

	private record Part(Item item, int total, Component name) {
	}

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

	/** La dernière catégorie regardée, quand aucun bloc n'est choisi. */
	private static int lastFamily;

	private final InteractionHand hand;
	final Catalog catalog;
	private final Set<Integer> held = new HashSet<>();
	private final List<Row> rows = new ArrayList<>();
	private final Map<Item, Boolean> flat = new HashMap<>();
	private int x, y, w, h, tile, columns, lines, familyW, cardW, buttonH, firstFamily;
	int family, scroll;
	private @Nullable Press press;
	@Nullable Block hovered, shown, expanded;
	private long shownSince;
	// La fiche du bloc montré, préparée une fois.
	private List<Part> parts = List.of();
	private List<String> about = List.of();
	private @Nullable KeyMapping guideKey;

	public PaletteScreen(InteractionHand hand) {
		super(Component.translatable("gui.sctoolui.title"));
		this.hand = hand;
		catalog = new Catalog(hand);
		Block selected = selected();
		int known = catalog.familyOf(selected);
		family = Math.clamp(known >= 0 ? known : lastFamily, 0, Math.max(0, catalog.families.size() - 1));
		if (known >= 0) {
			shown = selected;
			Block leader = ConstructionDefinitions.leader(selected);
			expanded = ConstructionDefinitions.variants(leader).isEmpty() ? null : leader;
		} else if (!catalog.families.isEmpty()) {
			shown = catalog.families.get(family).blocks().getFirst();
		}
	}

	private @Nullable Block selected() {
		return minecraft.player == null ? null : ConstructionToolItem.selectedBlock(minecraft.player.getItemInHand(hand));
	}

	// ---------------------------------------------------------------- mise en place

	@Override
	protected void init() {
		boolean large = height >= 400 && width >= 700;
		tile = large ? 44 : 36;
		int most = Math.min(width - 12, large ? 640 : 520), around = PAD * 2 + GAP + BAR + GAP;
		familyW = Math.clamp(most * 19 / 100, 86, 112);
		columns = Math.max(2, (most - around - familyW - Math.max(104, most * 34 / 100)) / tile);
		cardW = Math.min(190, most - around - familyW - columns * tile);
		w = around + familyW + cardW + columns * tile;
		lines = Math.clamp((height - 8 - HEAD - 5 - FOOT) / tile, 2, 7);
		h = HEAD + 5 + lines * tile + FOOT;
		x = (width - w) / 2;
		y = Math.max(2, (height - h) / 2);
		buttonH = Math.clamp(body() / Math.max(1, catalog.families.size()), 13, 24);
		arrange();
		Block selected = selected();
		for (int i = 0; i < rows.size(); i++) {
			if (rows.get(i).blocks.contains(selected)) {
				reveal(i);
			}
		}
		if (shown != null) {
			show(shown);
		}
	}

	private int body() {
		return lines * tile;
	}

	/** Les lignes de la catégorie, celles des formes juste sous leur bloc. */
	private void arrange() {
		rows.clear();
		if (catalog.families.isEmpty()) {
			return;
		}
		lastFamily = family;
		List<Block> blocks = catalog.families.get(family).blocks();
		for (int i = 0; i < blocks.size(); i += columns) {
			List<Block> line = blocks.subList(i, Math.min(blocks.size(), i + columns));
			rows.add(new Row(line, false));
			if (expanded != null && line.contains(expanded)) {
				List<Block> forms = ConstructionDefinitions.variants(expanded).stream().map(ConstructionDefinitions.Entry::block).toList();
				for (int f = 0; f < forms.size(); f += columns) {
					rows.add(new Row(forms.subList(f, Math.min(forms.size(), f + columns)), true));
				}
			}
		}
		scroll = Math.clamp(scroll, 0, maxScroll());
		int visible = Math.max(1, body() / buttonH);
		firstFamily = Math.clamp(firstFamily, Math.max(0, family - visible + 1), Math.min(family, Math.max(0, catalog.families.size() - visible)));
	}

	private int maxScroll() {
		return Math.max(0, rows.size() - lines);
	}

	private void reveal(int row) {
		scroll = Math.clamp(scroll, Math.max(0, row - lines + 1), row);
		scroll = Math.clamp(scroll, 0, maxScroll());
	}

	private void open(int next) {
		if (next >= 0 && next < catalog.families.size() && next != family) {
			family = next;
			scroll = 0;
			arrange();
			show(catalog.families.get(family).blocks().getFirst());
			click();
		}
	}

	private void show(Block block) {
		if (block != shown || shownSince == 0) {
			shownSince = Util.getMillis();
		}
		shown = block;
		parts = new ArrayList<>();
		ConstructionDefinition definition = catalog.definition(block);
		for (int i = 0; definition != null && i < definition.unitCount(); i++) {
			Item item = definition.unit(i);
			if (parts.stream().noneMatch(part -> part.item == item)) {
				parts.add(new Part(item, definition.totalOf(item), Component.translatable(item.getDescriptionId())));
			}
		}
		String key = ConstructionDefinitions.descriptionKey(block);
		about = new ArrayList<>();
		if (Language.getInstance().has(key)) {
			font.getSplitter().splitLines(Component.translatable(key), w - PAD * 2, Style.EMPTY).forEach(line -> about.add(line.getString()));
			if (about.size() > 2) {
				about = List.of(about.get(0), fit(Component.literal(String.join(" ", about.subList(1, about.size()))), w - PAD * 2));
			}
		}
		guideKey = GuideLink.key(block.asItem());
	}

	// ---------------------------------------------------------------- où est la souris

	private int top() {
		return y + HEAD + 5;
	}

	private int gridX() {
		return x + PAD + familyW + GAP;
	}

	private int cardX() {
		return gridX() + columns * tile + BAR + GAP;
	}

	private int barX() {
		return x + PAD;
	}

	private int barY() {
		return y + h - 6 - SLOT;
	}

	private int originalX() {
		return x + w - 14;
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private @Nullable Block blockAt(double mx, double my) {
		if (!in(mx, my, gridX(), top(), columns * tile, body())) {
			return null;
		}
		int row = scroll + (int) (my - top()) / tile, column = (int) (mx - gridX()) / tile;
		return row < rows.size() && column < rows.get(row).blocks.size() ? rows.get(row).blocks.get(column) : null;
	}

	private int familyAt(double mx, double my) {
		int at = in(mx, my, x + PAD, top(), familyW, body()) ? firstFamily + (int) (my - top()) / buttonH : -1;
		return at < catalog.families.size() && (at - firstFamily + 1) * buttonH <= body() ? at : -1;
	}

	private int slotAt(double mx, double my) {
		return in(mx, my, barX(), barY(), SLOT * ConstructionShortcuts.SLOTS, SLOT) ? (int) (mx - barX()) / SLOT : -1;
	}

	/** Le milieu de la case d'un bloc, s'il est à l'écran (pour les essais). */
	public double @Nullable [] cellCenter(Block block) {
		for (int row = scroll; row < Math.min(rows.size(), scroll + lines); row++) {
			int column = rows.get(row).blocks.indexOf(block);
			if (column >= 0) {
				return new double[] {gridX() + (column + 0.5) * tile, top() + (row - scroll + 0.5) * tile};
			}
		}
		return null;
	}

	/** Le milieu du bouton d'une catégorie (pour les essais). */
	public double[] familyCenter(int index) {
		return new double[] {x + PAD + familyW / 2.0, top() + (index - firstFamily + 0.5) * buttonH};
	}

	/** Le milieu d'un emplacement de la barre (pour les essais). */
	public double[] slotCenter(int slot) {
		return new double[] {barX() + (slot + 0.5) * SLOT, barY() + SLOT / 2.0};
	}

	double[] originalCenter() {
		return new double[] {originalX() + 4, y + HEAD / 2.0};
	}

	int aboutLines(Block block) {
		String key = ConstructionDefinitions.descriptionKey(block);
		return Language.getInstance().has(key) ? font.split(Component.translatable(key), w - PAD * 2).size() : 0;
	}

	/** Ce qui manque au joueur pour finir le bloc montré, pièce par pièce. */
	boolean[] missing() {
		boolean[] missing = new boolean[parts.size()];
		for (int i = 0; i < missing.length; i++) {
			missing[i] = owned(parts.get(i)) < parts.get(i).total;
		}
		return missing;
	}

	boolean allFamiliesShown() {
		return catalog.families.size() * buttonH <= body();
	}

	/** Ce qui dépasse de l'écran, ou null. */
	@Nullable String outside() {
		return x < 0 || y < 0 || x + w > width || y + h > height ? "panneau " + x + "," + y + " " + w + "x" + h + " dans " + width + "x" + height : null;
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
			show(hovered);
		}
		g.fill(x, y, x + w, y + h, PANEL);
		g.outline(x, y, w, h, EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + HEAD - 1, INSET);
		g.fill(x + 1, y + HEAD - 1, x + w - 1, y + HEAD, DIM);
		g.fill(x + 1, y + 1, x + 4, y + HEAD - 1, AMBER);
		g.text(font, title, x + 9, y + 4, AMBER, false);
		boolean original = in(mx, my, originalX() - 2, y + 1, 14, HEAD - 2);
		for (int i = 0; i < 9; i++) {
			int dx = originalX() + i % 3 * 3, dy = y + 4 + i / 3 * 3;
			g.fill(dx, dy, dx + 2, dy + 2, original ? AMBER : SOFT);
		}
		if (original) {
			g.setTooltipForNextFrame(font, Component.translatable("gui.sctoolui.original"), mx, my);
		}
		families(g, dragging ? -1 : familyAt(mx, my));
		grid(g);
		if (shown != null) {
			card(g, shown, mx, my);
			about(g);
		}
		bar(g, mx, my, dragging);
		if (dragging) {
			g.item(new ItemStack(press.block), mx - 8, my - 8);
		}
	}

	private void families(GuiGraphicsExtractor g, int hot) {
		for (int i = firstFamily; i < catalog.families.size() && (i - firstFamily + 1) * buttonH <= body(); i++) {
			Catalog.Family shown = catalog.families.get(i);
			int bx = x + PAD, by = top() + (i - firstFamily) * buttonH, bh = buttonH - 2;
			boolean open = i == family;
			g.fill(bx, by, bx + familyW, by + bh, open || i == hot ? TILE_HOT : TILE);
			g.outline(bx, by, familyW, bh, open ? AMBER : TILE_EDGE);
			float scale = Math.min(1.0F, (bh - 2) / 16.0F);
			g.pose().pushMatrix();
			g.pose().translate(bx + 3, by + (bh - 16 * scale) / 2.0F);
			g.pose().scale(scale, scale);
			g.item(new ItemStack(shown.blocks().getFirst()), 0, 0);
			g.pose().popMatrix();
			g.text(font, fit(shown.name(), familyW - 25), bx + 22, by + (bh - 8 + 1) / 2, open ? AMBER : TEXT, false);
		}
		int visible = body() / buttonH, count = catalog.families.size();
		if (count > visible) {
			int length = Math.max(12, body() * visible / count), at = top() + (body() - length) * firstFamily / (count - visible);
			g.fill(x + PAD + familyW + 1, at, x + PAD + familyW + 3, at + length, SOFT);
		}
	}

	private void grid(GuiGraphicsExtractor g) {
		Block selected = selected();
		int gx = gridX(), gy = top();
		g.fill(gx - 1, gy - 1, gx + columns * tile, gy + body(), INSET);
		List<ItemRenderers.Spot> solid = new ArrayList<>(), plain = new ArrayList<>();
		for (int row = scroll; row < Math.min(rows.size(), scroll + lines); row++) {
			Row line = rows.get(row);
			for (int column = 0; column < line.blocks.size(); column++) {
				Block block = line.blocks.get(column);
				int tx = gx + column * tile, ty = gy + (row - scroll) * tile;
				g.fill(tx, ty, tx + tile - 1, ty + tile - 1, block == hovered ? TILE_HOT : line.forms ? FORMS : TILE);
				if (block == selected || block == hovered || block == expanded) {
					g.outline(tx, ty, tile - 1, tile - 1, block == hovered && block != selected ? CHOSEN : block == selected ? AMBER : DIM);
				}
				(flat.computeIfAbsent(block.asItem(), ItemRenderers::flat) ? plain : solid).add(new ItemRenderers.Spot(block.asItem(), tx - gx + (tile - 1) / 2.0F, ty - gy + (tile - 1) / 2.0F, tile * 0.78F));
			}
		}
		var state = ((GuiGraphicsAccessor) g).sctoolui$state();
		if (!solid.isEmpty()) {
			state.addPicturesInPictureState(new ItemRenderers.GridView(gx, gy, gx + columns * tile, gy + body(), solid));
		}
		if (!plain.isEmpty()) {
			state.addPicturesInPictureState(new ItemRenderers.FlatGridView(gx, gy, gx + columns * tile, gy + body(), plain));
		}
		for (int row = scroll; row < Math.min(rows.size(), scroll + lines); row++) {
			for (int column = 0; column < rows.get(row).blocks.size(); column++) {
				marks(g, rows.get(row).blocks.get(column), gx + column * tile, gy + (row - scroll) * tile);
			}
		}
		if (maxScroll() > 0) {
			int sx = gx + columns * tile + 1, length = Math.max(12, body() * lines / rows.size());
			int at = gy + (body() - length) * scroll / maxScroll();
			g.fill(sx, gy, sx + 3, gy + body(), INSET);
			g.fill(sx, at, sx + 3, at + length, SOFT);
		}
	}

	/** Le coin ambre des blocs qui ont des formes ou des styles, et la taille des trappes. */
	private void marks(GuiGraphicsExtractor g, Block block, int tx, int ty) {
		String size = DecoLink.size(block);
		if (size != null) {
			g.fill(tx + 1, ty + 1, tx + font.width(size) + 4, ty + 11, 0xD0181B1F);
			g.text(font, size, tx + 3, ty + 2, TEXT, false);
		}
		if (size != null || !ConstructionDefinitions.variants(block).isEmpty()) {
			for (int i = 0; i < 6; i++) {
				g.fill(tx + tile - 9 + i, ty + tile - 4 - i, tx + tile - 3, ty + tile - 3 - i, AMBER);
			}
		}
	}

	private void card(GuiGraphicsExtractor g, Block block, int mx, int my) {
		int cx = cardX(), cy = top(), bottom = cy + body();
		g.fill(cx, cy - 1, cx + cardW, bottom, INSET);
		g.outline(cx, cy - 1, cardW, body() + 1, EDGE);
		ConstructionDefinition definition = catalog.definition(block);
		double power = PowerRatings.maxOutputMW(block);
		Component styles = DecoLink.styles(block);
		List<FormattedCharSequence> name = font.split(block.getName(), cardW - 10);
		int names = Math.min(2, name.size()), facts = (definition == null ? 0 : 2) + (power > 0.0 ? 1 : 0) + (styles == null ? 0 : 1);
		// Le bloc prend la place que le reste laisse.
		int text = names * LINE + 4 + facts * LINE + 5, room = body() - text;
		int step = Math.clamp((room - 40) / Math.max(1, parts.size()), 11, 13), pictureH = Math.clamp(room - parts.size() * step, Math.min(40, room / 2), 96);
		boolean packed = parts.size() * step > room - pictureH;
		int size = Math.min(pictureH, cardW - 10);
		((GuiGraphicsAccessor) g).sctoolui$state().addPicturesInPictureState(new ItemRenderers.TurningView(cx + 2, cy + 1, cx + cardW - 2, cy + 1 + pictureH,
			block.asItem(), size * 0.8F, (float) ((Util.getMillis() - shownSince) % 12000L / 12000.0 * Math.PI * 2.0) + 0.0001F));
		int ty = cy + pictureH + 2;
		for (int i = 0; i < names; i++) {
			g.text(font, name.get(i), cx + 5, ty, AMBER, false);
			ty += LINE;
		}
		ty += 2;
		boolean free = minecraft.player == null || minecraft.player.hasInfiniteMaterials();
		int across = packed ? 2 : 1, partW = (cardW - 6) / across;
		for (int i = 0; i < parts.size(); i++) {
			Part part = parts.get(i);
			int px = cx + 3 + i % across * partW, py = ty + i / across * step;
			int have = owned(part);
			boolean missing = have < part.total;
			if (missing) {
				g.fill(px, py, px + partW - 1, py + step - 1, RED_ROW);
			}
			g.pose().pushMatrix();
			g.pose().translate(px + 1, py);
			g.pose().scale((step - 1) / 16.0F, (step - 1) / 16.0F);
			g.item(new ItemStack(part.item), 0, 0);
			g.pose().popMatrix();
			String count = free ? "×" + part.total : have + "/" + part.total;
			int countX = packed ? px + 15 : px + partW - 3 - font.width(count), ink = (step - 8) / 2 + py;
			g.text(font, count, countX, ink, missing ? RED : free ? TEXT : SOFT, false);
			String called = packed ? "" : fit(part.name, partW - 21 - font.width(count));
			g.text(font, called, px + 15, ink, missing ? RED : TEXT, false);
			// Le nom entier de la pièce sous la souris, quand il n'est pas déjà écrit.
			if (in(mx, my, px, py, partW, step) && !called.equals(part.name.getString())) {
				g.setTooltipForNextFrame(font, part.name, mx, my);
			}
		}
		ty = bottom - facts * LINE - 2;
		if (styles != null) {
			g.text(font, fit(styles, cardW - 8), cx + 5, ty, AMBER, false);
			ty += LINE;
		}
		if (power > 0.0) {
			g.text(font, fit(Component.translatable(block instanceof BatteryBlock ? "gui.spacecraft.palette.discharge" : "gui.spacecraft.palette.output",
				PowerFormat.megawatts(power)), cardW - 8), cx + 5, ty, CYAN, false);
			ty += LINE;
		}
		if (definition != null) {
			g.text(font, Component.translatable("gui.sctoolui.weld", String.format(Locale.ROOT, "%.0f", definition.buildSeconds())), cx + 5, ty, SOFT, false);
			g.text(font, Component.translatable("gui.sctoolui.mass", MassFormat.kilograms(BlockMass.whole(block))), cx + 5, ty + LINE, SOFT, false);
		}
	}

	private int owned(Part part) {
		return minecraft.player == null || minecraft.player.hasInfiniteMaterials() ? part.total : minecraft.player.getInventory().countItem(part.item);
	}

	private void about(GuiGraphicsExtractor g) {
		int ay = top() + body() + 5;
		for (int i = 0; i < about.size(); i++) {
			g.text(font, about.get(i), x + PAD, ay + i * LINE, TEXT, false);
		}
	}

	private void bar(GuiGraphicsExtractor g, int mx, int my, boolean dragging) {
		if (minecraft.player == null) {
			return;
		}
		Inventory inventory = minecraft.player.getInventory();
		int by = barY(), hot = slotAt(mx, my);
		g.fill(x + 1, by - 4, x + w - 1, by - 3, DIM);
		for (int slot = 0; slot < ConstructionShortcuts.SLOTS; slot++) {
			int sx = barX() + slot * SLOT;
			ItemStack stack = inventory.getItem(slot);
			g.fill(sx, by, sx + SLOT - 1, by + SLOT - 1, slot == hot ? TILE_HOT : TILE);
			g.outline(sx, by, SLOT - 1, SLOT - 1, dragging && slot == hot ? AMBER : slot == inventory.getSelectedSlot() ? CHOSEN : TILE_EDGE);
			if (!stack.isEmpty() && !(dragging && press.from == slot)) {
				g.item(stack, sx + 1, by + 1);
				g.itemDecorations(font, stack, sx + 1, by + 1);
				if (!ConstructionShortcuts.isShortcut(stack)) {
					g.fill(sx + 1, by + 1, sx + SLOT - 2, by + SLOT - 2, VEIL);
				} else if (slot == hot && !dragging) {
					g.setTooltipForNextFrame(font, stack.getHoverName(), mx, my);
				}
			}
		}
		int left = barX() + SLOT * ConstructionShortcuts.SLOTS + GAP, right = x + w - PAD;
		if (guideKey != null) {
			// La touche dessinée comme une touche, et ce qu'elle fait.
			Component key = guideKey.getTranslatedKeyMessage(), what = Component.translatable("gui.sctoolui.guide");
			int keyW = Math.max(13, font.width(key) + 8);
			List<FormattedCharSequence> told = font.split(what, Math.max(40, right - left - keyW - 5));
			if (told.size() > 2) {
				told = font.split(Component.translatable("gui.sctoolui.guide.short"), 100);
			}
			int widest = told.stream().mapToInt(font::width).max().orElse(0), kx = right - widest - 5 - keyW;
			g.fill(kx, by + 3, kx + keyW, by + 16, TILE);
			g.outline(kx, by + 3, keyW, 13, AMBER);
			g.text(font, key, kx + (keyW - font.width(key) + 1) / 2, by + 6, AMBER, false);
			for (int i = 0; i < Math.min(2, told.size()); i++) {
				g.text(font, told.get(i), right - widest, by + (told.size() == 1 ? 6 : 1 + i * LINE), TEXT, false);
			}
			right = kx - GAP;
		}
		if (!minecraft.player.hasInfiniteMaterials() && !ConstructionShortcuts.hasRealTool(minecraft.player)) {
			List<FormattedCharSequence> need = font.split(Component.translatable("gui.sctoolui.need"), Math.max(40, right - left));
			for (int i = 0; i < Math.min(2, need.size()); i++) {
				g.text(font, need.get(i), left, by + (need.size() == 1 ? 6 : 1 + i * LINE), RED, false);
			}
		} else {
			Component mine = Component.translatable("gui.sctoolui.bar");
			if (font.width(mine) <= right - left) {
				g.text(font, mine, left, by + 6, SOFT, false);
			}
		}
	}

	private String fit(Component text, int room) {
		String whole = text.getString();
		return font.width(whole) <= room ? whole : font.plainSubstrByWidth(whole, Math.max(0, room - font.width("…"))) + "…";
	}

	// ---------------------------------------------------------------- gestes

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		int slot = slotAt(mx, my);
		Block block = blockAt(mx, my);
		if (event.button() == 1) {
			if (slot >= 0 && shortcut(slot) != null) {
				ConstructionClient.sendShortcut(ConstructionShortcutPayload.remove(slot));
			}
			return slot >= 0 || block != null && ScToolUi.rightClick(this, block) || super.mouseClicked(event, doubleClick);
		}
		if (event.button() == 0) {
			if (in(mx, my, originalX() - 2, y + 1, 14, HEAD - 2)) {
				click();
				ScToolUi.openOriginal(hand);
				return true;
			}
			if (familyAt(mx, my) >= 0) {
				open(familyAt(mx, my));
				return true;
			}
			Block taken = slot >= 0 ? shortcut(slot) : block;
			if (taken != null) {
				press = new Press(taken, slot, mx, my);
			}
			if (taken != null || slot >= 0) {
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
				choose(done.block);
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

	/** Un bloc se prend et ferme le menu ; un bloc qui a des formes les déplie. */
	private void choose(Block block) {
		ConstructionSelection carried = ConstructionToolItem.carried(
			minecraft.player == null ? null : ConstructionToolItem.selection(minecraft.player.getItemInHand(hand)), block);
		ConstructionClient.select(hand, block, carried.facing(), carried.orientation());
		click();
		if (ConstructionDefinitions.variants(block).isEmpty()) {
			onClose();
			return;
		}
		expanded = expanded == block ? null : block;
		arrange();
		for (int i = 0; expanded != null && i < rows.size(); i++) {
			if (rows.get(i).forms) {
				reveal(i);
				break;
			}
		}
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sideways, double amount) {
		int step = amount > 0 ? -1 : amount < 0 ? 1 : 0;
		if (in(mx, my, x + PAD, top(), familyW, body())) {
			open(family + step);
		} else {
			scroll = Math.clamp(scroll + step, 0, maxScroll());
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (ModKeyMappings.CONSTRUCTION_PALETTE.matches(event)) {
			onClose();
			return true;
		}
		boolean repeat = !held.add(event.key());
		if (guideKey != null && shown != null && guideKey.matches(event)) {
			Screen guide = repeat ? null : GuideLink.open(shown.asItem(), this);
			if (guide != null) {
				held.clear();
				minecraft.gui.setScreen(guide);
			}
			return true;
		}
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

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

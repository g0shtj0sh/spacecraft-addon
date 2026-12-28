package fr.spacestorage.client;

import com.spacecraft.client.logic.LogicUi;
import fr.spacestorage.StorageMenu;
import fr.spacestorage.StoragePayloads;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * L'écran du stockage central : une grande grille où chaque objet n'a qu'une case, quelle que soit sa quantité, une recherche, et
 * l'inventaire du joueur dessous. L'origine du menu (leftPos, topPos) est le haut de l'inventaire : la grille monte au-dessus,
 * d'autant de rangées que la fenêtre en laisse la place.
 */
public final class StorageScreen extends AbstractContainerScreen<StorageMenu> {
	private static final int COLUMNS = 12, CELL = 18, WIDTH = 241, LOWER = 96, HEAD = 36, MIN_ROWS = 3, MAX_ROWS = 9;
	private static final int GRID_X = 8, SIDE_X = 180;
	/** Gardés d'une ouverture à l'autre. */
	private static String looked = "";
	private static int sort;
	private static final String[] SORTS = {"count", "name", "type"};
	private static final int HEADING = 13;

	private static final class Line {
		final int id;
		final ItemStack stack;
		final String name, text;
		final ItemKind kind;
		long count;

		Line(int id, ItemStack stack) {
			this.id = id;
			this.stack = stack;
			name = stack.getHoverName().getString();
			kind = ItemKind.of(stack);
			var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
			text = plain(name + " " + stack.getItem().getName(stack).getString() + " " + key.getPath().replace('_', ' ') + " @" + key.getNamespace());
		}
	}

	/** Une rangée de cases, ou le titre d'un type au-dessus d'elles. {@code y} : depuis le haut du contenu. */
	private record Row(int y, int from, int to, @Nullable ItemKind heading) {
		int height() {
			return heading == null ? CELL : HEADING;
		}
	}

	private final Map<Integer, Line> lines = new HashMap<>();
	private final List<Row> layout = new ArrayList<>();
	private int contentHeight;
	/** Les lignes affichées, dans l'ordre. */
	private final List<Line> shown = new ArrayList<>();
	private StoragePayloads.@Nullable State state;
	private long total;
	private boolean stale = true, resort = true, received;
	private EditBox search;
	private int rows, top;
	private double scroll, scrollGoal;
	private boolean dragging, pressed;

	public StorageScreen(StorageMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, LOWER);
	}

	@Override
	protected void init() {
		super.init();
		rows = Math.clamp((height - 8 - LOWER - HEAD) / CELL, MIN_ROWS, MAX_ROWS);
		int upper = HEAD + rows * CELL;
		top = Math.max(0, (height - upper - LOWER) / 2);
		topPos = top + upper;
		search = new EditBox(font, leftPos + 23, top + 21, 128, 10, Component.translatable("gui.spacestorage.search"));
		search.setMaxLength(40);
		search.setBordered(false);
		search.setTextShadow(false);
		search.setTextColor(LogicUi.TEXT);
		search.setHint(Component.translatable("gui.spacestorage.search").withColor(LogicUi.TEXT_DIM));
		search.setValue(looked);
		search.setResponder(value -> {
			looked = value;
			resort = true;
			scrollGoal = 0;
		});
		addRenderableWidget(search);
		resort = true;
	}

	// ---------------------------------------------------------------- données

	void receive(StoragePayloads.State state) {
		this.state = state;
		received = true;
	}

	void receive(StoragePayloads.Contents contents) {
		for (StoragePayloads.Entry entry : contents.entries()) {
			Line line = lines.get(entry.id());
			if (line == null) {
				if (entry.stack().isEmpty()) {
					continue;
				}
				line = new Line(entry.id(), entry.stack());
				lines.put(line.id, line);
			}
			total += entry.count() - line.count;
			line.count = entry.count();
		}
		stale = true;
	}

	private static String plain(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
	}

	/** Tant que la souris est sur la grille, les cases ne bougent pas sous le clic : les nouveautés vont à la fin. */
	private void arrange(boolean hovered) {
		if (!resort && (!stale || hovered && !shown.isEmpty())) {
			if (stale) {
				Set<Line> there = new HashSet<>(shown);
				List<Line> fresh = matching();
				fresh.removeIf(there::contains);
				shown.addAll(fresh);
				if (!fresh.isEmpty()) {
					arrangeRows();
				}
			}
			return;
		}
		shown.clear();
		shown.addAll(matching());
		arrangeRows();
		stale = false;
		resort = false;
	}

	private void arrangeRows() {
		layout.clear();
		int y = 0;
		for (int i = 0; i < shown.size();) {
			ItemKind kind = shown.get(i).kind;
			if (sort == 2 && (i == 0 || shown.get(i - 1).kind != kind)) {
				layout.add(new Row(y, i, i, kind));
				y += HEADING;
			}
			int end = i + 1;
			while (end < shown.size() && end - i < COLUMNS && (sort != 2 || shown.get(end).kind == kind)) {
				end++;
			}
			layout.add(new Row(y, i, end, null));
			y += CELL;
			i = end;
		}
		contentHeight = y;
	}

	private List<Line> matching() {
		String[] words = plain(looked).trim().split("\\s+");
		List<Line> found = new ArrayList<>();
		next:
		for (Line line : lines.values()) {
			if (line.count <= 0) {
				continue;
			}
			for (String word : words) {
				if (!line.text.contains(word)) {
					continue next;
				}
			}
			found.add(line);
		}
		Comparator<Line> name = Comparator.comparing(line -> plain(line.name));
		Comparator<Line> count = Comparator.<Line>comparingLong(line -> -line.count).thenComparing(name);
		found.sort(sort == 1 ? name : sort == 2 ? Comparator.<Line, ItemKind>comparing(line -> line.kind).thenComparing(count) : count);
		return found;
	}

	/** 950, 12,4k, 3,1M : toujours assez court pour une case. */
	static String brief(long count) {
		if (count < 1000) {
			return Long.toString(count);
		}
		String units = "kMGT";
		double value = count;
		int unit = -1;
		while (value >= 1000 && unit < 3) {
			value /= 1000;
			unit++;
		}
		// Arrondi vers le bas : on n'annonce jamais plus que le stock.
		String text = value >= 100 ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", Math.floor(value * 10) / 10).replace(".0", "");
		return text.replace(".", Component.translatable("spacestorage.decimal").getString()) + units.charAt(unit);
	}

	static String exact(long count) {
		String digits = Long.toString(count);
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < digits.length(); i++) {
			if (i > 0 && (digits.length() - i) % 3 == 0) {
				text.append(' ');
			}
			text.append(digits.charAt(i));
		}
		return text.toString();
	}

	// ---------------------------------------------------------------- dessin

	private int gridY() {
		return top + HEAD - 2;
	}

	private int overflow() {
		return Math.max(0, contentHeight - rows * CELL);
	}

	private boolean overGrid(double x, double y) {
		return LogicUi.inside(leftPos + GRID_X, gridY(), COLUMNS * CELL, rows * CELL, x, y);
	}

	private int cellAt(double x, double y) {
		if (!overGrid(x, y)) {
			return -1;
		}
		double at = y - gridY() + Math.round(scroll);
		for (Row row : layout) {
			if (row.heading == null && at >= row.y && at < row.y + CELL) {
				int index = row.from + (int) (x - leftPos - GRID_X) / CELL;
				return index < row.to ? index : -1;
			}
		}
		return -1;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		arrange(overGrid(mouseX, mouseY));
		scrollGoal = Math.clamp(scrollGoal, 0, overflow());
		scroll = Math.abs(scrollGoal - scroll) < 0.5 ? scrollGoal : scroll + (scrollGoal - scroll) * Math.min(1, 0.45 * minecraft.getDeltaTracker().getRealtimeDeltaTicks() * 2);
		int x = leftPos, h = topPos + LOWER - top;
		LogicUi.panel(g, x, top, WIDTH, h);
		LogicUi.header(g, x, top, WIDTH);
		g.text(font, LogicUi.trim(font, title.getString(), 130), x + 8, top + 5, LogicUi.AMBER, false);
		String sum = Component.translatable("gui.spacestorage.total", exact(total)).getString();
		g.text(font, sum, x + WIDTH - 8 - font.width(sum), top + 5, LogicUi.TEXT_DIM, false);
		// La barre de recherche et sa loupe.
		boolean typing = search.isFocused();
		g.fill(x + 7, top + 17, x + 167, top + 31, typing ? LogicUi.CYAN : LogicUi.EDGE_DARK);
		g.fill(x + 8, top + 18, x + 166, top + 30, 0xFF15181B);
		int lens = typing || !looked.isEmpty() ? LogicUi.CYAN : LogicUi.TEXT_DIM;
		g.fill(x + 12, top + 20, x + 16, top + 21, lens);
		g.fill(x + 12, top + 25, x + 16, top + 26, lens);
		g.fill(x + 11, top + 21, x + 12, top + 25, lens);
		g.fill(x + 16, top + 21, x + 17, top + 25, lens);
		g.fill(x + 16, top + 25, x + 18, top + 27, lens);
		g.fill(x + 18, top + 27, x + 19, top + 28, lens);
		if (!looked.isEmpty()) {
			g.text(font, "✕", x + 155, top + 20, LogicUi.inside(x + 152, top + 18, 14, 12, mouseX, mouseY) ? LogicUi.AMBER : LogicUi.TEXT_DIM, false);
		}
		boolean over = LogicUi.inside(x + 172, top + 18, 61, 12, mouseX, mouseY);
		LogicUi.button(g, font, x + 172, top + 18, 61, 12, Component.empty(), over, false, true);
		for (int i = 0; i < 3; i++) {
			g.fill(x + 176, top + 21 + i * 2 + i / 2, x + 183 - i * 2, top + 22 + i * 2 + i / 2, over ? LogicUi.AMBER : LogicUi.TEXT_DIM);
		}
		g.text(font, LogicUi.trim(font, Component.translatable("gui.spacestorage.sort." + SORTS[sort]).getString(), 46), x + 187, top + 20, LogicUi.TEXT, false);
		grid(g, mouseX, mouseY);
		// L'inventaire et, à sa droite, l'état du réseau.
		for (Slot slot : menu.slots) {
			int sx = x + slot.x, sy = topPos + slot.y;
			g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xFF434A53);
			g.fill(sx - 1, sy - 1, sx + 16, sy + 16, LogicUi.EDGE_DARK);
			g.fill(sx, sy, sx + 16, sy + 16, 0xFF181B1F);
		}
		network(g, x + SIDE_X, topPos + 13, WIDTH - SIDE_X - 9, LOWER - 21);
	}

	private void grid(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int x = leftPos + GRID_X, y = gridY(), w = COLUMNS * CELL, h = rows * CELL;
		LogicUi.well(g, x, y, w, h);
		g.fill(x, y, x + w, y + h, 0xFF2C333B);
		int shift = (int) Math.round(scroll), hovered = dragging ? -1 : cellAt(mouseX, mouseY);
		g.enableScissor(x, y, x + w, y + h);
		// Les chiffres tombent toujours sur des pixels entiers de l'écran.
		int gui = Math.max(1, (int) minecraft.getWindow().getGuiScale());
		float scale = Math.max(1, Math.round(gui * 0.6F)) / (float) gui;
		List<Row> seen = new ArrayList<>();
		for (Row row : layout) {
			if (row.y + row.height() > shift && row.y < shift + h) {
				seen.add(row);
			}
		}
		for (Row row : seen) {
			int ry = y + row.y - shift;
			if (row.heading != null) {
				String label = row.heading.label().getString();
				g.fill(x, ry, x + w, ry + HEADING, 0xFF1B1F24);
				g.fill(x + 2, ry + 3, x + 4, ry + HEADING - 3, row.heading.color);
				g.text(font, label, x + 7, ry + 3, LogicUi.TEXT, false);
				g.fill(x + 11 + font.width(label), ry + 6, x + w - 3, ry + 7, 0xFF343C45);
				continue;
			}
			cells(g, x, ry, row.to - row.from, hovered - row.from);
			for (int i = row.from; i < row.to; i++) {
				Line line = shown.get(i);
				int cx = x + (i - row.from) * CELL;
				g.fakeItem(line.stack, cx, ry);
				g.itemDecorations(font, line.stack, cx, ry);
				if (line.count <= 0) {
					g.fill(cx, ry, cx + CELL - 1, ry + CELL - 1, 0xB01B2026);
				}
			}
		}
		for (int ry = y + contentHeight - shift; ry < y + h; ry += CELL) {
			cells(g, x, ry, 0, -1);
		}
		g.nextStratum();
		for (Row row : seen) {
			for (int i = row.from; i < row.to; i++) {
				Line line = shown.get(i);
				String count = brief(line.count);
				float tx = x + (i - row.from) * CELL + 16.5F - font.width(count) * scale, ty = y + row.y - shift + 16.5F - 8 * scale;
				g.pose().pushMatrix();
				g.pose().translate(Math.round(tx * gui) / (float) gui, Math.round(ty * gui) / (float) gui);
				g.pose().scale(scale, scale);
				g.text(font, count, 0, 0, line.count <= 0 ? LogicUi.BAD : 0xFFFFFFFF, true);
				g.pose().popMatrix();
			}
		}
		g.disableScissor();
		// Une lueur au bas de la grille et quatre coins, comme un écran.
		g.fillGradient(x, y + h - 26, x + w, y + h, 0x0054B8E2, 0x1E54B8E2);
		for (int i = 0; i < 4; i++) {
			boolean right = (i & 1) == 1, low = i > 1;
			int ex = right ? x + w - 8 : x - 2, ey = low ? y + h + 1 : y - 2, vx = right ? x + w + 1 : x - 2, vy = low ? y + h - 7 : y - 2;
			g.fill(ex, ey, ex + 10, ey + 1, LogicUi.CYAN);
			g.fill(vx, vy, vx + 1, vy + 9, LogicUi.CYAN);
		}
		if (overflow() > 0) {
			int bx = x + w + 3, thumb = thumb();
			int ty = y + (int) Math.round((h - thumb) * scroll / overflow());
			g.fill(bx, y, bx + 4, y + h, LogicUi.EDGE_DARK);
			boolean over = dragging || LogicUi.inside(bx - 1, y, 7, h, mouseX, mouseY);
			g.fill(bx, ty, bx + 4, ty + thumb, over ? LogicUi.AMBER : LogicUi.EDGE_LIGHT);
		}
		if (shown.isEmpty() && received && state != null) {
			String key = !state.online() ? "offline" : state.containers() == 0 && total == 0 ? "alone" : total == 0 ? "empty" : "nomatch";
			boolean hint = key.equals("offline") || key.equals("alone");
			int cy = y + h / 2 - (hint ? 10 : 4);
			g.centeredText(font, Component.translatable("gui.spacestorage." + key), x + w / 2, cy, key.equals("offline") ? LogicUi.BAD : LogicUi.TEXT);
			if (hint) {
				g.centeredText(font, Component.translatable("gui.spacestorage." + key + ".hint"), x + w / 2, cy + 12, LogicUi.TEXT_DIM);
			}
		}
	}

	private static void cells(GuiGraphicsExtractor g, int x, int y, int full, int hovered) {
		for (int column = 0; column < COLUMNS; column++) {
			int cx = x + column * CELL;
			boolean on = column == hovered && column < full;
			g.fill(cx, y, cx + CELL - 1, y + CELL - 1, on ? 0xFF2F4650 : column < full ? 0xFF14181C : 0xFF1B1F24);
			if (on) {
				g.outline(cx, y, CELL - 1, CELL - 1, LogicUi.CYAN);
			}
		}
	}

	private int thumb() {
		int h = rows * CELL;
		return Math.max(12, h * h / (h + overflow()));
	}

	private void network(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		LogicUi.well(g, x, y, w, h);
		if (state == null) {
			return;
		}
		double part = state.slots() == 0 ? 0 : (double) state.used() / state.slots();
		int color = part >= 0.95 ? LogicUi.BAD : part >= 0.75 ? LogicUi.AMBER : LogicUi.CYAN;
		g.text(font, LogicUi.trim(font, Component.translatable("gui.spacestorage.containers").getString(), w - 6), x + 4, y + 5, LogicUi.TEXT_DIM, false);
		g.text(font, Integer.toString(state.containers()), x + 4, y + 16, LogicUi.TEXT, false);
		g.text(font, LogicUi.trim(font, Component.translatable("gui.spacestorage.full").getString(), w - 6), x + 4, y + 34, LogicUi.TEXT_DIM, false);
		g.text(font, state.slots() == 0 ? "-" : (int) Math.floor(part * 100) + " %", x + 4, y + 45, state.slots() == 0 ? LogicUi.TEXT_DIM : color, false);
		// La jauge : dix crans.
		int gx = x + 4, gw = w - 8, step = gw / 10;
		for (int i = 0; i < 10; i++) {
			g.fill(gx + i * step, y + 59, gx + (i + 1) * step - 1, y + 67, part * 10 > i ? color : 0xFF343A41);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		g.text(font, playerInventoryTitle, StorageMenu.INVENTORY_X - 1, 3, LogicUi.TEXT_DIM, false);
	}

	@Override
	protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int index = dragging || !menu.getCarried().isEmpty() ? -1 : cellAt(mouseX, mouseY);
		if (index >= 0) {
			Line line = shown.get(index);
			List<Component> text = new ArrayList<>(getTooltipFromContainerItem(line.stack));
			text.add(1, Component.translatable("gui.spacestorage.stock", exact(line.count)).withColor(LogicUi.AMBER));
			g.setTooltipForNextFrame(font, text, line.stack.getTooltipImage(), mouseX, mouseY);
		} else if (state != null && LogicUi.inside(leftPos + SIDE_X, topPos + 13, WIDTH - SIDE_X - 9, LOWER - 21, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable("gui.spacestorage.slots", exact(state.used()), exact(state.slots())), mouseX, mouseY);
		} else if (LogicUi.inside(leftPos + 172, top + 18, 61, 12, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable("gui.spacestorage.sort.tip"), mouseX, mouseY);
		} else {
			super.extractTooltip(g, mouseX, mouseY);
		}
	}

	// ---------------------------------------------------------------- souris et clavier

	private void send(int kind, int id) {
		ClientPlayNetworking.send(new StoragePayloads.Action(menu.containerId, kind, id));
	}

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double x = event.x(), y = event.y();
		int button = event.button();
		pressed = true;
		if (LogicUi.inside(leftPos + 7, top + 17, 160, 14, x, y)) {
			if (button == 1 || LogicUi.inside(leftPos + 152, top + 18, 14, 12, x, y)) {
				search.setValue("");
			}
			setFocused(search);
			search.setFocused(true);
			return search.mouseClicked(event, doubleClick) || true;
		}
		search.setFocused(false);
		setFocused(null);
		if (LogicUi.inside(leftPos + 172, top + 18, 61, 12, x, y)) {
			sort = (sort + (button == 1 ? 2 : 1)) % 3;
			scrollGoal = 0;
			resort = true;
			click();
			return true;
		}
		if (overflow() > 0 && LogicUi.inside(leftPos + GRID_X + COLUMNS * CELL + 1, gridY(), 7, rows * CELL, x, y)) {
			dragging = true;
			drag(y);
			return true;
		}
		if (overGrid(x, y)) {
			if (button > 1) {
				return true;
			}
			int index = cellAt(x, y);
			if (!menu.getCarried().isEmpty()) {
				send(button == 0 ? StoragePayloads.PUT_ALL : StoragePayloads.PUT_ONE, 0);
			} else if (index >= 0 && shown.get(index).count > 0) {
				send(event.hasShiftDown() ? StoragePayloads.TAKE_TO_INVENTORY : button == 0 ? StoragePayloads.TAKE_STACK : StoragePayloads.TAKE_HALF, shown.get(index).id);
			}
			return true;
		}
		pressed = false;
		return super.mouseClicked(event, doubleClick);
	}

	private void drag(double y) {
		int h = rows * CELL, thumb = thumb();
		scrollGoal = Math.clamp((y - gridY() - thumb / 2.0) / (h - thumb), 0, 1) * overflow();
		scroll = scrollGoal;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			drag(event.y());
			return true;
		}
		return pressed || super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		// Un clic pris par la grille ne doit pas aussi finir en clic d'inventaire.
		if (pressed) {
			pressed = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (LogicUi.inside(leftPos, top, WIDTH, topPos - top, x, y)) {
			scrollGoal = Math.clamp(scrollGoal - Math.signum(dy) * CELL, 0, overflow());
			return true;
		}
		return super.mouseScrolled(x, y, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (search.isFocused()) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE || event.key() == GLFW.GLFW_KEY_ENTER) {
				search.setFocused(false);
				setFocused(null);
				return true;
			}
			// La touche d'inventaire s'écrit dans la recherche au lieu de fermer l'écran.
			search.keyPressed(event);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected boolean hasClickedOutside(double x, double y, int left, int topEdge) {
		return !LogicUi.inside(leftPos, top, WIDTH, topPos + LOWER - top, x, y);
	}
}

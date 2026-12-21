package fr.spacecraftsuit.client.gui;

import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.logic.LogicUi;
import fr.spacecraftsuit.Finish;
import fr.spacecraftsuit.Marking;
import fr.spacecraftsuit.PieceLook;
import fr.spacecraftsuit.SuitLook;
import fr.spacecraftsuit.SuitSlot;
import fr.spacecraftsuit.VisorLook;
import fr.spacecraftsuit.client.ClientLooks;
import fr.spacecraftsuit.client.Outfits;
import fr.spacecraftsuit.client.Thumbnail;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** L'onglet Scaphandre : rubriques à gauche, aperçu au milieu, choix à droite. Tout s'applique immédiatement. */
public final class SuitScreen extends Screen {
	private static final int MARGIN = 8;
	private static final int CONTENT_Y = 20;
	private static final int LIST_WIDTH = 66;
	private static final int ROW = 13;
	private static final int GAP = 3;
	private static final int UNDO_LIMIT = 50;
	/** Un glissement continu ne compte que pour une seule étape d'annulation. */
	private static final long SAME_GESTURE_MS = 400L;

	// Gardés d'une ouverture à l'autre.
	private static Section section = Section.HELMET;
	private static Section.Side side = Section.Side.BOTH;
	private static boolean editingDetail;
	private static boolean visorClosed = true;
	private static int outfitSlot = -1;
	private static final PieceLook STAR_LORD_PAINT = new PieceLook(SuitSlot.STAR_LORD, 0x3A404C, 0xA87424, Finish.MATTE);
	private static @Nullable PieceLook helmetBefore;
	/** Resté sur les couleurs en changeant de pièce, on y reste. */
	private static boolean viewingColors;

	private final Deque<SuitLook> history = new ArrayDeque<>();
	private long lastGesture;
	private boolean confirmingDelete;

	private int left;
	private int top;
	private int panelWidth;
	private int panelHeight;
	private int rightX;
	private int rightWidth;
	/** Largeur disponible à droite, moins la barre de défilement s'il y en a une. */
	private int columnWidth;
	private @Nullable ScrollPage page;
	private @Nullable Section pageSection;
	private boolean fillingPage;
	private int colorsY;

	private float turn = 25.0F;
	private float pitch = 5.0F;
	private boolean pressingPreview;
	private double dragged;
	private @Nullable Section pointed;

	public SuitScreen() {
		super(Component.translatable("spacecraft_suit.title"));
	}

	// --- Mise en page ---

	@Override
	protected void init() {
		panelWidth = Math.clamp(width - 8L, 300, 380);
		panelHeight = Math.clamp(height - 40L, 199, 226);
		// Même ligne que l'inventaire et les autres onglets, si la place le permet.
		top = Math.max(28, Math.min((height - 166) / 2, height - panelHeight - 4));
		left = (width - panelWidth) / 2;
		rightWidth = Mth.clamp(panelWidth * 43 / 100, 132, 164) / 4 * 4;
		rightX = left + panelWidth - MARGIN - rightWidth;
		columnWidth = rightWidth;
		double scrolled = page != null && pageSection == section ? page.target() : -1.0;
		page = null;
		pageSection = section;
		SuitTabs.addOwnTabs(width / 2, top, this::addRenderableWidget);

		addHeader();
		addSections();
		button(previewX(), previewBottom() + GAP, previewWidth(), text("preview.visor"), () -> !visorClosed, () -> visorClosed = !visorClosed)
			.setTooltip(Tooltip.create(text("preview.visor.tip")));

		int y = top + CONTENT_Y + 11;
		switch (section) {
			case VISOR -> addVisor(y);
			case MARKING -> addMarking(y);
			case LIGHTS -> addColors(y + 32, () -> look().lights(), c -> drag(look().withLights(c)));
			case OUTFITS -> addOutfits(y, scrolled);
			default -> addPieces(y, scrolled);
		}
	}

	private void addHeader() {
		int right = left + panelWidth - 5;
		FlatButton power = new FlatButton(right - 74, top + 3, 74, 12, text("enabled"), () -> look().enabled(),
			() -> change(look().withEnabled(!look().enabled()))) {
			@Override
			public Component getMessage() {
				return text(look().enabled() ? "enabled" : "disabled");
			}
		};
		power.setTooltip(Tooltip.create(text("enabled.tip")));
		addRenderableWidget(power);
		FlatButton undo = new FlatButton(right - 74 - 52, top + 3, 50, 12, text("undo"), () -> false, this::undo) {
			@Override
			protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
				active = !history.isEmpty();
				super.extractContents(graphics, mouseX, mouseY, partialTick);
			}
		};
		undo.setTooltip(Tooltip.create(text("undo.tip")));
		addRenderableWidget(undo);
	}

	private void addSections() {
		int step = (panelHeight - CONTENT_Y - MARGIN) / Section.ALL.length;
		for (Section each : Section.ALL) {
			addRenderableWidget(new FlatButton(left + MARGIN, top + CONTENT_Y + each.ordinal() * step, LIST_WIDTH, step - 1, each.title(),
				() -> section == each, () -> open(each)) {
				@Override
				boolean isPointedAt() {
					return super.isPointedAt() || pointed == each;
				}
			}.alignLeft());
		}
	}

	/** Ouvre la page qui défile ; ce qui suit s'y ajoute jusqu'à closePage. */
	private ScrollPage openPage(int y) {
		page = new ScrollPage(rightX, y, rightWidth, contentBottom() - y, section.title());
		columnWidth = rightWidth - ScrollPage.BAR_WIDTH - 3;
		fillingPage = true;
		return page;
	}

	private void closePage(double scroll) {
		fillingPage = false;
		page.jumpTo(scroll);
		addRenderableWidget(page);
	}

	private <T extends AbstractWidget> T put(T widget) {
		return fillingPage ? page.add(widget) : addRenderableWidget(widget);
	}

	private int columns() {
		return columnWidth < 140 ? 3 : 4;
	}

	private boolean atColors() {
		return page != null && page.target() > Math.min(colorsY, page.maxScrollAmount()) / 2.0;
	}

	private void addPieces(int y, double scrolled) {
		if (section.sided()) {
			y = segments(y, Section.Side.ALL.length, i -> Section.Side.ALL[i].title(), i -> side == Section.Side.ALL[i], i -> side = Section.Side.ALL[i]);
		}
		y = segments(y, 2, i -> text(i == 0 ? "page.models" : "page.colors"), i -> atColors() == (i == 1), i -> {
			viewingColors = i == 1;
			page.scrollTo(i == 0 ? 0 : colorsY);
		});
		ScrollPage scroll = openPage(y);
		SuitSlot family = slot();
		boolean accessories = section == Section.ACCESSORIES;
		int count = accessories ? family.models() : family.choices();
		int columns = columns();
		int size = columnWidth / columns;
		int selectedRow = 0;
		for (int i = 0; i < count; i++) {
			int choice = i;
			boolean empty = !accessories && family.modelOf(i) < 0;
			if (!accessories && look().piece(family).choice() == i) {
				selectedRow = i / columns;
			}
			put(new CardButton(rightX + i % columns * size, y + i / columns * size, size - 1, size - 1,
				accessories ? SuitSlot.accessoryTitle(i) : family.choiceTitle(i), "piece_" + i, "✕",
				() -> empty ? null : new Thumbnail.Piece(look().withPiece(slot(), choose(slot(), look().piece(slot()), choice)), slot(), choice),
				() -> accessories ? look().wears(choice) : slots().stream().allMatch(s -> look().piece(s).choice() == choice),
				() -> change(accessories ? look().withAccessories(look().accessories() ^ 1 << choice) : chooseModel(choice))));
		}
		y += (count + columns - 1) / columns * size + 2 * GAP;
		colorsY = y - scroll.getY();
		y = segments(y, Finish.ALL.length, i -> Finish.ALL[i].title(), i -> look().piece(slot()).finish() == Finish.ALL[i],
			i -> change(editSlots(p -> p.withFinish(Finish.ALL[i]))));
		y = segments(y, 2, i -> text(i == 0 ? "color.main" : "color.detail"), i -> editingDetail == (i == 1), i -> editingDetail = i == 1);
		// Le bloc des couleurs tient tout entier à l'écran une fois en bas de la page.
		int everywhere = y + Math.min(84, scroll.getHeight() - 2 * (ROW + GAP) - ROW - GAP) + GAP;
		button(rightX, everywhere, columnWidth, text("color.everywhere"), () -> false, () -> {
			PieceLook source = look().piece(slot());
			change(look().withEveryPiece(p -> p.paintedLike(source)));
		}).setTooltip(Tooltip.create(text("color.everywhere.tip")));
		addColors(y, everywhere - GAP,
			() -> editingDetail ? look().piece(slot()).detail() : look().piece(slot()).main(),
			c -> drag(editSlots(p -> editingDetail ? p.withDetail(c) : p.withMain(c))));
		closePage(scrolled >= 0 ? scrolled : viewingColors ? colorsY : scroll.toReveal(selectedRow * size, size));
	}

	private void addVisor(int y) {
		int size = rightWidth / 3;
		for (VisorLook.Type type : VisorLook.Type.ALL) {
			addRenderableWidget(new CardButton(rightX + type.ordinal() * size, y, size - 1, size - 1, type.title(), "visor_" + type.ordinal(), "",
				() -> new Thumbnail.Piece(look().withVisor(look().visor().withType(type)), SuitSlot.HELMET, look().piece(SuitSlot.HELMET).choice()),
				() -> look().visor().type() == type,
				() -> {
					change(look().withVisor(look().visor().withType(type)));
					rebuildWidgets();
				}));
		}
		y += size + GAP;
		VisorLook.Type current = look().visor().type();
		if (current == VisorLook.Type.TINTED) {
			addRenderableWidget(new Slider(rightX, y, rightWidth, ROW, VisorLook.MIN_OPACITY, VisorLook.MAX_OPACITY,
				v -> Component.translatable("spacecraft_suit.visor.opacity", v), () -> look().visor().opacity(),
				v -> drag(look().withVisor(look().visor().withOpacity(v)))));
			y += ROW + GAP;
		}
		if (current != VisorLook.Type.CLEAR) {
			addColors(y, () -> look().visor().color(), c -> drag(look().withVisor(look().visor().withColor(c))));
		}
	}

	private void addMarking(int y) {
		EditBox box = new EditBox(font, rightX, y + 1, rightWidth, 16, text("marking.text"));
		box.setMaxLength(Marking.MAX_LENGTH);
		box.setHint(text("marking.hint"));
		box.setValue(look().marking().text());
		box.setResponder(value -> drag(look().withMarking(look().marking().withText(value))));
		addRenderableWidget(box);
		y += 20 + GAP;
		button(rightX, y, rightWidth / 2 - 1, text("marking.chest"), () -> look().marking().chest(),
			() -> change(look().withMarking(look().marking().withPlaces(!look().marking().chest(), look().marking().back()))));
		button(rightX + rightWidth / 2, y, rightWidth / 2, text("marking.back"), () -> look().marking().back(),
			() -> change(look().withMarking(look().marking().withPlaces(look().marking().chest(), !look().marking().back()))));
		addColors(y + ROW + 2 * GAP, () -> look().marking().color(), c -> drag(look().withMarking(look().marking().withColor(c))));
	}

	private void addOutfits(int y, double scrolled) {
		y += addOutfitTools(y);
		openPage(y);
		int columns = columns();
		int cardWidth = columnWidth / columns;
		int cardHeight = cardWidth * 3 / 2;
		for (int i = 0; i < Outfits.SLOTS; i++) {
			int slot = i;
			Outfits.Outfit saved = Outfits.get(slot);
			put(new CardButton(rightX + i % columns * cardWidth, y + i / columns * cardHeight, cardWidth - 1, cardHeight - 1,
				saved == null ? text("outfit.empty") : Component.literal(saved.name()), "outfit_" + i, "+",
				() -> saved == null ? null : new Thumbnail.Outfit(saved.look()),
				() -> outfitSlot == slot,
				() -> {
					if (saved == null) {
						saveOutfit(slot, Component.translatable("spacecraft_suit.outfit.name", slot + 1).getString());
					} else {
						change(saved.look().withEnabled(true));
					}
					outfitSlot = slot;
					confirmingDelete = false;
					rebuildWidgets();
				}));
		}
		closePage(Math.max(0, scrolled));
	}

	/** Nom et boutons de la tenue choisie, ou l'aide ; renvoie la hauteur prise. */
	private int addOutfitTools(int y) {
		int taken = 14 + ROW + 2 * GAP;
		Outfits.Outfit chosen = chosenOutfit();
		if (chosen == null) {
			return taken;
		}
		int slot = outfitSlot;
		EditBox box = new EditBox(font, rightX, y, rightWidth, 14, text("outfit.rename"));
		box.setMaxLength(Outfits.NAME_LENGTH);
		box.setValue(chosen.name());
		box.setResponder(value -> {
			Outfits.Outfit now = Outfits.get(slot);
			if (now != null) {
				Outfits.put(slot, new Outfits.Outfit(value, now.look()));
			}
		});
		addRenderableWidget(box);
		y += 14 + GAP;
		button(rightX, y, rightWidth / 2 - 1, text("outfit.replace"), () -> false, () -> {
			Outfits.Outfit now = chosenOutfit();
			saveOutfit(slot, now == null ? "" : now.name());
			rebuildWidgets();
		}).setTooltip(Tooltip.create(text("outfit.replace.tip")));
		button(rightX + rightWidth / 2, y, rightWidth / 2, text(confirmingDelete ? "outfit.delete.sure" : "outfit.delete"), () -> confirmingDelete, () -> {
			if (confirmingDelete) {
				Outfits.remove(slot);
				outfitSlot = -1;
			}
			confirmingDelete = !confirmingDelete;
			rebuildWidgets();
		});
		return taken;
	}

	private static Outfits.@Nullable Outfit chosenOutfit() {
		return outfitSlot < 0 ? null : Outfits.get(outfitSlot);
	}

	private static void saveOutfit(int slot, String name) {
		Outfits.put(slot, new Outfits.Outfit(name, look().withEnabled(true)));
	}

	private void addColors(int y, IntSupplier current, IntConsumer change) {
		addColors(y, Math.min(contentBottom(), y + 84), current, change);
	}

	/** La palette, avec le code de la couleur sous les couleurs prêtes. */
	private void addColors(int y, int bottom, IntSupplier current, IntConsumer change) {
		ColorPicker picker = new ColorPicker(rightX, y, columnWidth, bottom - y, current, change);
		EditBox hex = new EditBox(font, picker.presetsX() - 2, bottom - 13, rightX + columnWidth - picker.presetsX() + 2, 13, text("color.hex")) {
			/** Premier clic : tout est sélectionné, on n'a plus qu'à taper ou coller. */
			@Override
			public void onClick(MouseButtonEvent event, boolean doubleClick) {
				boolean first = !isFocused();
				super.onClick(event, doubleClick);
				if (first) {
					setCursorPosition(getValue().length());
					setHighlightPos(0);
				}
			}

			@Override
			public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
				String code = String.format(Locale.ROOT, "%06X", current.getAsInt());
				if (!isFocused() && !getValue().equals(code)) {
					setValue(code);
					// Sinon le champ se cale sur la fin et cache le premier caractère.
					setCursorPosition(0);
					setHighlightPos(0);
				}
				super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
			}
		};
		hex.setMaxLength(7);
		hex.setTooltip(Tooltip.create(text("color.hex.tip")));
		hex.setResponder(typed -> {
			String digits = typed.startsWith("#") ? typed.substring(1) : typed;
			if (hex.isFocused() && digits.matches("[0-9a-fA-F]{6}")) {
				change.accept(Integer.parseInt(digits, 16));
			}
		});
		// Avant la palette, qui l'entoure et prendrait ses clics.
		put(hex);
		put(picker);
	}

	/** Une rangée de boutons dont un seul est allumé ; renvoie la hauteur de la rangée suivante. */
	private int segments(int y, int count, IntFunction<Component> titles, IntPredicate lit, IntConsumer pick) {
		for (int i = 0; i < count; i++) {
			int value = i;
			int x0 = columnWidth * i / count;
			int x1 = columnWidth * (i + 1) / count;
			button(rightX + x0, y, x1 - x0 - (i < count - 1 ? 1 : 0), titles.apply(i), () -> lit.test(value), () -> pick.accept(value));
		}
		return y + ROW + GAP;
	}

	private FlatButton button(int x, int y, int buttonWidth, Component label, BooleanSupplier lit, Runnable action) {
		return put(new FlatButton(x, y, buttonWidth, ROW, label, lit, action));
	}

	private int contentBottom() {
		return top + panelHeight - MARGIN;
	}

	private int previewX() {
		return left + MARGIN + LIST_WIDTH + 4;
	}

	private int previewWidth() {
		return rightX - 5 - previewX();
	}

	private int previewBottom() {
		return contentBottom() - ROW - GAP;
	}

	private static Component text(String key) {
		return Component.translatable("spacecraft_suit." + key);
	}

	// --- Modifications ---

	private static SuitLook look() {
		return ClientLooks.own();
	}

	private static List<SuitSlot> slots() {
		return section.slots(side);
	}

	/** L'emplacement montré quand la rubrique en regroupe deux. */
	private static SuitSlot slot() {
		return slots().getFirst();
	}

	private static SuitLook chooseModel(int choice) {
		SuitLook look = look();
		for (SuitSlot slot : slots()) {
			PieceLook piece = look.piece(slot);
			PieceLook chosen = choose(slot, piece, choice);
			if (slot == SuitSlot.HELMET && choice == SuitSlot.STAR_LORD && piece.choice() != choice) {
				helmetBefore = piece;
			}
			look = look.withPiece(slot, chosen);
		}
		return look;
	}

	/** Le casque de Star-Lord arrive avec ses couleurs du film ; en le quittant sans y toucher, on retrouve les siennes. */
	private static PieceLook choose(SuitSlot slot, PieceLook piece, int choice) {
		if (slot != SuitSlot.HELMET || choice == piece.choice()) {
			return piece.withChoice(choice);
		}
		if (choice == SuitSlot.STAR_LORD) {
			return STAR_LORD_PAINT;
		}
		return piece.equals(STAR_LORD_PAINT) && helmetBefore != null ? helmetBefore.withChoice(choice) : piece.withChoice(choice);
	}

	private static SuitLook editSlots(UnaryOperator<PieceLook> change) {
		SuitLook look = look();
		for (SuitSlot slot : slots()) {
			look = look.withPiece(slot, change.apply(look.piece(slot)));
		}
		return look;
	}

	private void open(Section chosen) {
		rememberView();
		section = chosen;
		confirmingDelete = false;
		// On montre ce qu'on va modifier.
		if (facingAway() != (chosen == Section.BACK)) {
			turn = chosen == Section.BACK ? 205.0F : 25.0F;
		}
		rebuildWidgets();
	}

	private void rememberView() {
		if (page != null && pageSection != Section.OUTFITS) {
			viewingColors = atColors();
		}
	}

	private boolean facingAway() {
		return Mth.cos(turn * Mth.DEG_TO_RAD) < 0.0F;
	}

	private void change(SuitLook look) {
		apply(look, true);
	}

	/** Modification répétée pendant un glissement ou une frappe. */
	private void drag(SuitLook look) {
		long now = Util.getMillis();
		apply(look, now - lastGesture > SAME_GESTURE_MS);
		lastGesture = now;
	}

	private void apply(SuitLook wanted, boolean newStep) {
		SuitLook before = look();
		// Première tenue : on l'enfile tout de suite, sinon le joueur croirait que rien ne marche.
		SuitLook look = ClientLooks.isNew() ? wanted.withEnabled(true) : wanted;
		if (look.equals(before)) {
			return;
		}
		if (newStep) {
			history.push(before);
			if (history.size() > UNDO_LIMIT) {
				history.removeLast();
			}
		}
		ClientLooks.edit(look);
	}

	private void undo() {
		if (!history.isEmpty()) {
			ClientLooks.edit(history.pop());
			lastGesture = 0L;
			rebuildWidgets();
		}
	}

	// --- Dessin ---

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(graphics, mouseX, mouseY, partialTick);
		Thumbnail.newFrame();
		LogicUi.panel(graphics, left, top, panelWidth, panelHeight);
		LogicUi.header(graphics, left, top, panelWidth);
		if (ClientLooks.serverKnowsUs()) {
			graphics.text(font, title, left + MARGIN, top + 6, LogicUi.AMBER, false);
		} else {
			LogicUi.text(graphics, font, text("server_missing").getString(), left + MARGIN, top + 6, panelWidth - 144, LogicUi.BAD, false, mouseX, mouseY);
		}
		graphics.fill(previewX(), top + CONTENT_Y, previewX() + previewWidth(), previewBottom(), LogicUi.EDGE_DARK);
		graphics.fillGradient(previewX() + 1, top + CONTENT_Y + 1, previewX() + previewWidth() - 1, previewBottom() - 1, 0xFF141B2B, 0xFF39475C);
		Component hovered = hoveredCard(mouseX, mouseY);
		FlatButton.label(graphics, hovered == null ? heading() : section.title().copy().append(" · ").append(hovered),
			rightX, top + CONTENT_Y, rightWidth, hovered == null ? LogicUi.TEXT_DIM : LogicUi.TEXT, true);
		if (section == Section.LIGHTS) {
			graphics.textWithWordWrap(font, text("lights.help"), rightX, top + CONTENT_Y + 12, rightWidth, LogicUi.TEXT_DIM, false);
		} else if (section == Section.OUTFITS && chosenOutfit() == null) {
			graphics.textWithWordWrap(font, text("outfit.help"), rightX, top + CONTENT_Y + 12, rightWidth, LogicUi.TEXT_DIM, false);
		}
	}

	private @Nullable Component hoveredCard(int mouseX, int mouseY) {
		if (page != null) {
			CardButton card = page.cardAt(mouseX, mouseY);
			return card == null ? null : card.getMessage();
		}
		return children().stream().filter(c -> c instanceof CardButton && c.isMouseOver(mouseX, mouseY))
			.map(c -> ((CardButton) c).getMessage()).findFirst().orElse(null);
	}

	/** Rubrique et nom de ce qui est choisi : « Casque · Pionnier ». */
	private Component heading() {
		Component chosen = switch (section) {
			case VISOR -> look().visor().type().title();
			case ACCESSORIES -> Component.translatable("spacecraft_suit.accessories.worn",
				Integer.bitCount(look().accessories()), SuitSlot.ACCESSORY.models());
			case MARKING, LIGHTS, OUTFITS -> null;
			default -> {
				int choice = look().piece(slot()).choice();
				boolean same = slots().stream().allMatch(s -> look().piece(s).choice() == choice);
				yield same ? slot().choiceTitle(choice) : text("different");
			}
		};
		return chosen == null ? section.title() : section.title().copy().append(" · ").append(chosen);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		pointed = pressingPreview ? pointed : partAt(mouseX, mouseY);
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		preview(graphics);
		if (pointed != null && !pressingPreview) {
			graphics.nextStratum();
			graphics.centeredText(font, pointed.title(), previewX() + previewWidth() / 2, previewBottom() - 12, LogicUi.TEXT);
		}
	}

	private int previewScale() {
		return Math.min((previewBottom() - top - CONTENT_Y) * 2 / 5, previewWidth() * 2 / 3);
	}

	private void preview(GuiGraphicsExtractor graphics) {
		LocalPlayer player = minecraft.player;
		if (player == null) {
			return;
		}
		EntityRenderState[] result = new EntityRenderState[1];
		ClientLooks.preview(visorClosed, section == Section.BACK,
			() -> result[0] = minecraft.getEntityRenderDispatcher().getRenderer(player).createRenderState(player, 1.0F));
		EntityRenderState state = result[0];
		state.shadowPieces.clear();
		state.outlineColor = 0;
		if (state instanceof LivingEntityRenderState living) {
			living.bodyRot = 180.0F + turn;
			living.yRot = 0.0F;
			living.xRot = 0.0F;
			living.boundingBoxWidth /= living.scale;
			living.boundingBoxHeight /= living.scale;
			living.scale = 1.0F;
		}
		Quaternionf tilt = new Quaternionf().rotateX(pitch * Mth.DEG_TO_RAD);
		Quaternionf rotation = new Quaternionf().rotateZ(Mth.PI).mul(tilt);
		graphics.entity(state, previewScale(), new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + 0.06F, 0.0F), rotation, tilt,
			previewX() + 1, top + CONTENT_Y + 1, previewX() + previewWidth() - 1, previewBottom() - 1);
	}

	private boolean overPreview(double x, double y) {
		return LogicUi.inside(previewX(), top + CONTENT_Y, previewWidth(), previewBottom() - top - CONTENT_Y, x, y);
	}

	/** La rubrique de la partie du corps sous la souris. */
	private @Nullable Section partAt(double x, double y) {
		if (!overPreview(x, y)) {
			return null;
		}
		double across = Math.abs(x - previewX() - previewWidth() / 2.0) / previewScale();
		// En blocs au-dessus des pieds.
		double up = 0.96 - (y - (top + CONTENT_Y + previewBottom()) / 2.0) / previewScale();
		if (up > 1.40) {
			return up < 2.15 && across < 0.38 ? Section.HELMET : null;
		}
		if (up > 0.72) {
			double shoulders = 0.12 + 0.14 * Math.abs(Mth.cos(turn * Mth.DEG_TO_RAD));
			return across > 0.62 ? null : across > shoulders ? Section.ARMS : facingAway() ? Section.BACK : Section.TORSO;
		}
		return across > 0.38 || up < -0.05 ? null : up > 0.24 ? Section.LEGS : Section.BOOTS;
	}

	// --- Souris et clavier ---

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		lastGesture = 0L;
		if (event.button() == 0 && overPreview(event.x(), event.y())) {
			pressingPreview = true;
			dragged = 0.0;
			setFocused(null);
			return true;
		}
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		setFocused(null);
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (pressingPreview) {
			dragged += Math.abs(dx) + Math.abs(dy);
			turn -= (float) dx * 1.5F;
			pitch = Mth.clamp(pitch - (float) dy, -40.0F, 40.0F);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (pressingPreview) {
			pressingPreview = false;
			// Relâché sans avoir tourné : c'était un clic sur une pièce.
			Section part = dragged < 3.0 ? partAt(event.x(), event.y()) : null;
			if (part != null) {
				AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
				rememberView();
				section = part;
				rebuildWidgets();
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	/** La molette fait défiler la page où que soit la souris, sauf sur l'aperçu. */
	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (page != null && !overPreview(mouseX, mouseY)) {
			return page.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private @Nullable GuiEventListener deepestFocus() {
		return page != null && getFocused() == page ? page.getFocused() : getFocused();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (deepestFocus() instanceof EditBox box && box.canConsumeInput()) {
			if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
				setFocused(null);
				return true;
			}
			return super.keyPressed(event);
		}
		if (event.key() == GLFW.GLFW_KEY_Z && event.hasControlDownWithQuirk()) {
			undo();
			return true;
		}
		if (minecraft.options.keyInventory.matches(event) || ModKeyMappings.INVENTORY.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}
}

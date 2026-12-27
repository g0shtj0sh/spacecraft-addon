package fr.spaceradar.client;

import com.spacecraft.client.logic.ClientBlockScreens;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.CommonConfig;
import com.spacecraft.logic.config.ConfigValue;
import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarMenu;
import fr.spaceradar.RadarScan;
import fr.spaceradar.client.Contacts.Heard;
import fr.spaceradar.client.Scope.Blip;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.Vec3;

/** L'écran du radar : le balayage avec un point par grille, la liste de ce qu'il a trouvé, la portée et les deux boutons. */
public final class RadarScreen extends AbstractContainerScreen<RadarMenu> implements ClientBlockScreens.StateListener {
	private static final int W = 320, H = 196, LEFT = 8, TOP = 20, SCOPE = 146, SIDE = 162, SIDE_W = 150;
	private static final int LIST_Y = 32, ROW = 17, ROWS = 5, RANGE_Y = 124, COCKPIT_Y = 150, POWER_Y = 172;
	private static final String GUI = "gui.spaceradar.";
	private static final int STEPS = RadarScan.MAX_RANGE / RadarScan.RANGE_STEP;

	private boolean received, on, built = true, bad, turning, cockpit = true, dragging;
	private int kw, range = 1000, first;
	private long key;
	private String status = "";
	private List<Blip> blips = List.of();

	public RadarScreen(RadarMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, W, H);
	}

	@Override
	protected void init() {
		super.init();
		CompoundTag state = ClientBlockScreens.state(menu.containerId);
		if (state != null) {
			onState(state);
		}
	}

	@Override
	public void removed() {
		super.removed();
		ClientBlockScreens.forget(menu.containerId);
	}

	@Override
	public int stateContainerId() {
		return menu.containerId;
	}

	@Override
	public void onState(CompoundTag state) {
		received = true;
		on = state.getBooleanOr(BlockConfigService.ENABLED, false);
		built = state.getBooleanOr(BlockConfigService.FUNCTIONAL, true);
		CompoundTag custom = state.getCompoundOrEmpty(BlockConfigService.CUSTOM);
		status = custom.getStringOr(BlockConfigService.STATUS, "");
		bad = custom.getBooleanOr(BlockConfigService.STATUS_BAD, false);
		kw = custom.getIntOr(RadarBlockEntity.KW, 0);
		key = custom.getLongOr(RadarBlockEntity.KEY, 0);
		turning = custom.getBooleanOr(RadarBlockEntity.ON, false);
		for (BlockConfigService.FieldValue value : BlockConfigService.values(state)) {
			if (value.id() == RadarBlockEntity.FIELD_RANGE && value.value() instanceof ConfigValue.Num number && !dragging) {
				range = (int) Math.round(number.value());
			} else if (value.id() == RadarBlockEntity.FIELD_COCKPIT && value.value() instanceof ConfigValue.Bool shown) {
				cockpit = shown.value();
			}
		}
	}

	// ---------------------------------------------------------------- dessin

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
		super.extractBackground(g, mouseX, mouseY, partial);
		int x = leftPos, y = topPos;
		LogicUi.panel(g, x, y, W, H);
		LogicUi.header(g, x, y, W);
		g.text(font, LogicUi.trim(font, title.getString(), 180), x + 8, y + 5, LogicUi.AMBER, false);
		if (!received || minecraft.level == null) {
			return;
		}
		String power = kw + " kW";
		g.text(font, power, x + W - 8 - font.width(power), y + 5, bad ? LogicUi.BAD : LogicUi.TEXT_DIM, false);
		double now = minecraft.level.getGameTime() + partial;
		blips = turning ? blips(now) : List.of();
		first = Mth.clamp(first, 0, Math.max(0, blips.size() - ROWS));
		int over = hovered(mouseX, mouseY);
		scope(g, x + LEFT, y + TOP, now, over);
		list(g, x + SIDE, y + TOP, over);
		range(g, x + SIDE, y + RANGE_Y, mouseX, mouseY);
		toggle(g, x + SIDE, y + COCKPIT_Y, SIDE_W, 14, GUI + "cockpit", cockpit, LogicUi.inside(x + SIDE, y + COCKPIT_Y, SIDE_W, 14, mouseX, mouseY));
		toggle(g, x + LEFT, y + POWER_Y, W - 16, 16, GUI + (on ? "switch.on" : "switch.off"), on, LogicUi.inside(x + LEFT, y + POWER_Y, W - 16, 16, mouseX, mouseY));
		if (LogicUi.inside(x + SIDE, y + COCKPIT_Y, SIDE_W, 14, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable("tooltip.spaceradar.cockpit"), mouseX, mouseY);
		} else if (LogicUi.inside(x + SIDE, y + RANGE_Y, SIDE_W, 22, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable("tooltip.spaceradar.range"), mouseX, mouseY);
		}
	}

	/** Le haut du rond est la direction où regarde le joueur. */
	private List<Blip> blips(double now) {
		Heard heard = Contacts.of(key);
		if (heard == null) {
			return List.of();
		}
		var look = minecraft.gameRenderer.mainCamera().forwardVector();
		double fx = look.x(), fz = look.z(), flat = Math.hypot(fx, fz);
		if (flat < 1.0E-3) {
			fx = 0;
			fz = -1;
			flat = 1;
		}
		fx /= flat;
		fz /= flat;
		Vec3 place = ShipRadars.place(minecraft.level, key);
		return Scope.SCREEN.blips(heard, place != null ? place : heard.sweep().origin(), new Vec3(fx, 0, fz), new Vec3(-fz, 0, fx), new Vec3(0, 1, 0), now);
	}

	private void scope(GuiGraphicsExtractor g, int x, int y, double now, int over) {
		int cx = x + SCOPE / 2, cy = y + SCOPE / 2;
		g.fill(x - 1, y - 1, x + SCOPE + 1, y + SCOPE + 1, LogicUi.EDGE_LIGHT);
		Scope.SCREEN.background(g, x, y, turning ? 0xFFFFFFFF : 0xFF6A7278);
		if (!turning) {
			Component said = Component.translatable(!built ? GUI + "unbuilt" : on && !status.isEmpty() ? status : GUI + "off");
			int width = font.width(said);
			g.fill(cx - width / 2 - 4, cy - 7, cx + width / 2 + 4, cy + 7, 0xE00B1418);
			g.text(font, said, cx - width / 2, cy - 4, on || !built ? LogicUi.BAD : LogicUi.TEXT_DIM, false);
			return;
		}
		String half = Contacts.distance(range / 2.0).getString(), full = Contacts.distance(range).getString();
		g.text(font, half, cx + 3, cy - Scope.SCREEN.reach() / 2 - 9, 0xFF2F8EA0, false);
		g.text(font, full, x + SCOPE - 3 - font.width(full), y + 3, 0xFF2F8EA0, false);
		Scope.SCREEN.sweep(g, x, y, blips, range, now, over);
	}

	private void list(GuiGraphicsExtractor g, int x, int y, int over) {
		g.text(font, Component.translatable(GUI + "contacts"), x, y + 1, LogicUi.TEXT_DIM, false);
		String count = String.valueOf(blips.size());
		g.text(font, count, x + SIDE_W - font.width(count), y + 1, blips.isEmpty() ? LogicUi.TEXT_DIM : LogicUi.AMBER, false);
		int top = topPos + LIST_Y;
		LogicUi.well(g, x, top, SIDE_W, ROWS * ROW + 2);
		if (blips.isEmpty()) {
			g.text(font, Component.translatable(GUI + (turning ? "none" : "off")), x + 6, top + 6, LogicUi.TEXT_DIM, false);
			return;
		}
		boolean bar = blips.size() > ROWS;
		int width = SIDE_W - 2 - (bar ? 5 : 0);
		for (int i = 0; i < Math.min(ROWS, blips.size()); i++) {
			int index = first + i, ry = top + 1 + i * ROW;
			Blip blip = blips.get(index);
			if (index == over || (i & 1) == 1) {
				g.fill(x + 1, ry, x + 1 + width, ry + ROW, index == over ? LogicUi.ROW_HOVER : LogicUi.ROW_ALT);
			}
			int color = Contacts.color(blip.contact());
			Scope.mark(g, x + 7, ry + ROW / 2, blip.contact(), color, 2);
			String far = Contacts.distance(blip.distance()).getString();
			g.text(font, LogicUi.trim(font, Contacts.name(blip.contact()).getString(), width - 22 - font.width(far)), x + 15, ry + 1, LogicUi.TEXT, false);
			g.text(font, far, x + width - 2 - font.width(far), ry + 1, color, false);
			g.pose().pushMatrix();
			g.pose().translate(x + 15, ry + 10);
			g.pose().scale(0.7F, 0.7F);
			g.text(font, detail(blip), 0, 0, LogicUi.TEXT_DIM, false);
			g.pose().popMatrix();
		}
		if (bar) {
			LogicUi.scrollbar(g, x + SIDE_W - 5, top + 1, ROWS * ROW, first, ROWS, blips.size());
		}
	}

	/** « 35 m/s, 120 m plus haut » : ce qui aide à la rejoindre. */
	private static String detail(Blip blip) {
		int height = (int) Math.round(blip.height());
		String moving = blip.speed() >= 1 ? Component.translatable(GUI + "speed", Math.round(blip.speed())).getString()
			: Component.translatable(GUI + (blip.contact().powered() || blip.contact().ship().isEmpty() ? "still" : "quiet")).getString();
		return Math.abs(height) < 10 ? moving : moving + ", " + Component.translatable(GUI + (height > 0 ? "above" : "below"), Math.abs(height)).getString();
	}

	private void range(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
		g.text(font, Component.translatable(GUI + "range"), x, y, LogicUi.TEXT_DIM, false);
		String value = Contacts.distance(range).getString();
		g.text(font, value, x + SIDE_W - font.width(value), y, LogicUi.AMBER, false);
		LogicUi.well(g, x, y + 11, SIDE_W, 10);
		int steps = range / RadarScan.RANGE_STEP, slot = (SIDE_W - 4) / STEPS, left = x + (SIDE_W - slot * STEPS) / 2;
		boolean over = dragging || LogicUi.inside(x, y + 11, SIDE_W, 10, mouseX, mouseY);
		for (int i = 0; i < STEPS; i++) {
			g.fill(left + i * slot, y + 13, left + (i + 1) * slot - 1, y + 19, i < steps ? over ? 0xFFFFC84A : LogicUi.AMBER : 0xFF1B2025);
		}
	}

	private void toggle(GuiGraphicsExtractor g, int x, int y, int width, int height, String text, boolean value, boolean over) {
		g.fill(x - 1, y - 1, x + width + 1, y + height + 1, over ? LogicUi.AMBER : value ? LogicUi.GOOD : LogicUi.EDGE_LIGHT);
		g.fill(x, y, x + width, y + height, value ? 0xFF243327 : LogicUi.PANEL_INSET);
		g.text(font, LogicUi.trim(font, Component.translatable(text).getString(), width - 38), x + 6, y + height / 2 - 4, value ? LogicUi.GOOD : LogicUi.TEXT, false);
		int sx = x + width - 28, sy = y + height / 2 - 4;
		g.fill(sx, sy, sx + 22, sy + 8, LogicUi.EDGE_DARK);
		g.fill(sx + 1, sy + 1, sx + 21, sy + 7, value ? 0xFF3E7A36 : 0xFF3A4047);
		int knob = value ? sx + 13 : sx;
		g.fill(knob, sy - 1, knob + 9, sy + 9, LogicUi.EDGE_DARK);
		g.fill(knob + 1, sy, knob + 8, sy + 8, 0xFFC9CED4);
		g.fill(knob + 1, sy + 6, knob + 8, sy + 8, 0xFF8E969F);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	// ---------------------------------------------------------------- souris

	/** La grille sous la souris, dans la liste ou sur le rond ; -1 s'il n'y en a pas. */
	private int hovered(double mouseX, double mouseY) {
		int x = leftPos + SIDE, y = topPos + LIST_Y + 1;
		if (LogicUi.inside(x, y, SIDE_W, ROWS * ROW, mouseX, mouseY)) {
			int index = first + (int) (mouseY - y) / ROW;
			return index < blips.size() ? index : -1;
		}
		int cx = leftPos + LEFT + SCOPE / 2, cy = topPos + TOP + SCOPE / 2;
		for (int i = 0; i < blips.size(); i++) {
			if (Math.abs(mouseX - cx - blips.get(i).x()) <= 5 && Math.abs(mouseY - cy - blips.get(i).y()) <= 5) {
				return i;
			}
		}
		return -1;
	}

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	private void slide(double mouseX) {
		int slot = (SIDE_W - 4) / STEPS, left = leftPos + SIDE + (SIDE_W - slot * STEPS) / 2;
		range = Mth.clamp((int) Math.floor((mouseX - left) / slot) + 1, 1, STEPS) * RadarScan.RANGE_STEP;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (received && event.button() == 0) {
			if (LogicUi.inside(leftPos + LEFT, topPos + POWER_Y, W - 16, 16, event.x(), event.y())) {
				on = !on;
				click();
				ClientBlockScreens.send(menu.containerId, CommonConfig.ENABLED, new ConfigValue.Bool(on));
				return true;
			}
			if (LogicUi.inside(leftPos + SIDE, topPos + COCKPIT_Y, SIDE_W, 14, event.x(), event.y())) {
				cockpit = !cockpit;
				click();
				ClientBlockScreens.send(menu.containerId, RadarBlockEntity.FIELD_COCKPIT, new ConfigValue.Bool(cockpit));
				return true;
			}
			if (LogicUi.inside(leftPos + SIDE, topPos + RANGE_Y + 9, SIDE_W, 14, event.x(), event.y())) {
				dragging = true;
				slide(event.x());
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			slide(event.x());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging) {
			dragging = false;
			click();
			ClientBlockScreens.send(menu.containerId, RadarBlockEntity.FIELD_RANGE, new ConfigValue.Num(range));
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (blips.size() > ROWS && LogicUi.inside(leftPos + SIDE, topPos + LIST_Y, SIDE_W, ROWS * ROW, x, y)) {
			first = Mth.clamp(first - (int) Math.signum(dy), 0, blips.size() - ROWS);
			return true;
		}
		return super.mouseScrolled(x, y, dx, dy);
	}
}

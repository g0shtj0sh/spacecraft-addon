package fr.spaceradar.client;

import com.spacecraft.client.logic.ClientBlockScreens;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.CommonConfig;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.client.ship.PilotView;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarMenu;
import fr.spaceradar.RadarScan;
import fr.spaceradar.client.Contacts.Heard;
import fr.spaceradar.client.Scope.Blip;
import fr.spaceradar.client.Scope.Picture;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;

/** L'écran du radar : le balayage avec un point par grille, la liste de ce qu'il a trouvé, la portée et les deux boutons. */
public final class RadarScreen extends AbstractContainerScreen<RadarMenu> implements ClientBlockScreens.StateListener {
	private static final int W = 320, H = 232, LEFT = 8, SCOPE_Y = 38, SCOPE = 146, SIDE = 162, SIDE_W = 150;
	private static final int MODE_Y = 20, MODE_H = 14, HEAD_Y = 38, LIST_Y = 50, ROW = 17, ROWS = 5, RANGE_Y = 140, SPEED_Y = 164, COCKPIT_Y = 189, POWER_Y = 210;
	private static final int SPEEDS = RadarBlockEntity.MAX_SPEED / RadarBlockEntity.SPEED_STEP;
	private static final String GUI = "gui.spaceradar.";
	private static final int STEPS = RadarScan.MAX_RANGE / RadarScan.RANGE_STEP;

	private boolean received, on, built = true, bad, turning, cockpit = true, ores, dragging, pushing;
	private int kw, range = 1000, speed = RadarBlockEntity.SPEED, first;
	private long key;
	private String status = "";
	private Picture picture = new Picture(0, List.of());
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
			} else if (value.id() == RadarBlockEntity.FIELD_SPEED && value.value() instanceof ConfigValue.Num number && !pushing) {
				speed = (int) Math.round(number.value());
			} else if (value.id() == RadarBlockEntity.FIELD_COCKPIT && value.value() instanceof ConfigValue.Bool shown) {
				cockpit = shown.value();
			} else if (value.id() == RadarBlockEntity.FIELD_ORES && value.value() instanceof ConfigValue.Bool mode) {
				ores = mode.value();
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
		picture = turning ? picture(now) : new Picture(0, List.of());
		blips = picture.blips();
		first = Mth.clamp(first, 0, Math.max(0, blips.size() - ROWS));
		int over = hovered(mouseX, mouseY);
		scope(g, x + LEFT, y + SCOPE_Y, now, over);
		mode(g, x + SIDE, y + MODE_Y, false, mouseX, mouseY);
		mode(g, x + SIDE + SIDE_W / 2, y + MODE_Y, true, mouseX, mouseY);
		list(g, x + SIDE, y + HEAD_Y, over);
		slider(g, x + SIDE, y + RANGE_Y, "range", Contacts.distance(reach()), STEPS, steps(), reach() / RadarScan.RANGE_STEP, dragging, mouseX, mouseY);
		slider(g, x + SIDE, y + SPEED_Y, "sweep", Component.translatable(GUI + "turns", speed), SPEEDS, SPEEDS, speed / RadarBlockEntity.SPEED_STEP, pushing, mouseX, mouseY);
		toggle(g, x + SIDE, y + COCKPIT_Y, SIDE_W, 14, GUI + "cockpit", cockpit, LogicUi.inside(x + SIDE, y + COCKPIT_Y, SIDE_W, 14, mouseX, mouseY));
		toggle(g, x + LEFT, y + POWER_Y, W - 16, 16, GUI + (on ? "switch.on" : "switch.off"), on, LogicUi.inside(x + LEFT, y + POWER_Y, W - 16, 16, mouseX, mouseY));
		if (LogicUi.inside(x + SIDE, y + COCKPIT_Y, SIDE_W, 14, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable("tooltip.spaceradar.cockpit"), mouseX, mouseY);
		} else if (LogicUi.inside(x + SIDE, y + RANGE_Y, SIDE_W, 22, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable(ores ? "tooltip.spaceradar.range.ores" : "tooltip.spaceradar.range"), mouseX, mouseY);
		} else if (LogicUi.inside(x + SIDE, y + SPEED_Y, SIDE_W, 22, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable("tooltip.spaceradar.sweep"), mouseX, mouseY);
		} else if (LogicUi.inside(x + SIDE, y + MODE_Y, SIDE_W, MODE_H, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable("tooltip.spaceradar.mode." + (mouseX >= x + SIDE + SIDE_W / 2 ? "ores" : "grids")), mouseX, mouseY);
		}
	}

	/** Le haut du rond est la direction où regarde le joueur. */
	private Picture picture(double now) {
		Heard heard = Contacts.of(key);
		if (heard == null) {
			return new Picture(now / RadarBlockEntity.TURN * 2 * Math.PI, List.of());
		}
		ShipEntity ship = PilotView.pilotedShip();
		BlockPos seat = ship == null ? null : ship.seats().seatOf(minecraft.player.getId());
		Vec3 aboard = ShipRadars.place(minecraft.level, key);
		if (seat != null && aboard != null) { // assis à bord : le même rond que dans le cockpit
			ShipTransform pose = ship.getClientExtension() instanceof ClientShipState state ? state.currentTransform() : ship.getTransform();
			Quaterniond view = PilotView.seatFrame(ship, seat, pose, new Quaterniond());
			return Scope.SCREEN.picture(minecraft.level, key, heard, aboard, CockpitRadar.axis(view, 0, 0, -1), CockpitRadar.axis(view, 1, 0, 0), CockpitRadar.axis(view, 0, 1, 0), now);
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
		return Scope.SCREEN.picture(minecraft.level, key, heard, aboard != null ? aboard : heard.sweep().origin(), new Vec3(fx, 0, fz), new Vec3(-fz, 0, fx), new Vec3(0, 1, 0), now);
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
		String half = Contacts.distance(reach() / 2.0).getString(), full = Contacts.distance(reach()).getString();
		g.text(font, half, cx + 3, cy - Scope.SCREEN.reach() / 2 - 9, 0xFF2F8EA0, false);
		g.text(font, full, x + SCOPE - 3 - font.width(full), y + 3, 0xFF2F8EA0, false);
		Scope.SCREEN.sweep(g, x, y, picture, reach(), over);
	}

	/** Les minerais se voient à un kilomètre au plus. */
	private int reach() {
		return Math.min(range, steps() * RadarScan.RANGE_STEP);
	}

	private int steps() {
		return ores ? 1000 / RadarScan.RANGE_STEP : STEPS;
	}

	/** Une moitié du choix : les grilles ou les minerais. */
	private void mode(GuiGraphicsExtractor g, int x, int y, boolean which, int mouseX, int mouseY) {
		int width = SIDE_W / 2;
		boolean chosen = ores == which, over = LogicUi.inside(x, y, width, MODE_H, mouseX, mouseY);
		g.fill(x, y, x + width, y + MODE_H, chosen || over ? LogicUi.AMBER : LogicUi.EDGE_LIGHT);
		g.fill(x + 1, y + 1, x + width - 1, y + MODE_H - 1, chosen ? 0xFF3A2F16 : LogicUi.PANEL_INSET);
		String text = Component.translatable(GUI + "mode." + (which ? "ores" : "grids")).getString();
		g.text(font, text, x + (width - font.width(text)) / 2, y + 3, chosen ? LogicUi.AMBER : LogicUi.TEXT_DIM, false);
	}

	private void list(GuiGraphicsExtractor g, int x, int y, int over) {
		g.text(font, Component.translatable(GUI + (ores ? "veins" : "contacts")), x, y + 1, LogicUi.TEXT_DIM, false);
		String count = String.valueOf(blips.size());
		g.text(font, count, x + SIDE_W - font.width(count), y + 1, blips.isEmpty() ? LogicUi.TEXT_DIM : LogicUi.AMBER, false);
		int top = topPos + LIST_Y;
		LogicUi.well(g, x, top, SIDE_W, ROWS * ROW + 2);
		if (blips.isEmpty()) {
			g.text(font, Component.translatable(GUI + (!turning ? "off" : ores ? "none.ores" : "none")), x + 6, top + 6, LogicUi.TEXT_DIM, false);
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
		String moving = blip.contact().vein() ? Component.translatable(GUI + "blocks", blip.contact().blocks()).getString() : blip.speed() >= 1 ? Component.translatable(GUI + "speed", Math.round(blip.speed())).getString()
			: Component.translatable(GUI + (blip.contact().powered() || blip.contact().ship().isEmpty() ? "still" : "quiet")).getString();
		return Math.abs(height) < 10 ? moving : moving + ", " + Component.translatable(GUI + (height > 0 ? "above" : "below"), Math.abs(height)).getString();
	}

	/** Un réglage par crans : {@code open} crans possibles, {@code set} allumés. */
	private void slider(GuiGraphicsExtractor g, int x, int y, String name, Component value, int steps, int open, int set, boolean held, int mouseX, int mouseY) {
		g.text(font, Component.translatable(GUI + name), x, y, LogicUi.TEXT_DIM, false);
		g.text(font, value, x + SIDE_W - font.width(value), y, LogicUi.AMBER, false);
		LogicUi.well(g, x, y + 11, SIDE_W, 10);
		int slot = (SIDE_W - 4) / steps, left = x + (SIDE_W - slot * steps) / 2;
		boolean over = held || LogicUi.inside(x, y + 11, SIDE_W, 10, mouseX, mouseY);
		for (int i = 0; i < steps; i++) {
			g.fill(left + i * slot, y + 13, left + (i + 1) * slot - 1, y + 19, i < set ? over ? 0xFFFFC84A : LogicUi.AMBER : i < open ? 0xFF1B2025 : 0xFF0E1114);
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
		int cx = leftPos + LEFT + SCOPE / 2, cy = topPos + SCOPE_Y + SCOPE / 2;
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
		if (pushing) {
			speed = step(mouseX, SPEEDS, SPEEDS) * RadarBlockEntity.SPEED_STEP;
		} else {
			range = step(mouseX, STEPS, steps()) * RadarScan.RANGE_STEP;
		}
	}

	/** Le cran sous la souris. */
	private int step(double mouseX, int steps, int open) {
		int slot = (SIDE_W - 4) / steps, left = leftPos + SIDE + (SIDE_W - slot * steps) / 2;
		return Mth.clamp((int) Math.floor((mouseX - left) / slot) + 1, 1, open);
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
			if (LogicUi.inside(leftPos + SIDE, topPos + MODE_Y, SIDE_W, MODE_H, event.x(), event.y())) {
				boolean want = event.x() >= leftPos + SIDE + SIDE_W / 2;
				if (want != ores) {
					ores = want;
					first = 0;
					Contacts.forget(key);
					click();
					ClientBlockScreens.send(menu.containerId, RadarBlockEntity.FIELD_ORES, new ConfigValue.Bool(ores));
				}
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
			if (LogicUi.inside(leftPos + SIDE, topPos + SPEED_Y + 9, SIDE_W, 14, event.x(), event.y())) {
				pushing = true;
				slide(event.x());
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging || pushing) {
			slide(event.x());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (pushing) {
			pushing = false;
			click();
			ClientBlockScreens.send(menu.containerId, RadarBlockEntity.FIELD_SPEED, new ConfigValue.Num(speed));
			return true;
		}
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

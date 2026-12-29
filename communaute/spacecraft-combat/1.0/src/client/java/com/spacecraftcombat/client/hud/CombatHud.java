package com.spacecraftcombat.client.hud;

import com.spacecraft.client.hud.HudPalette;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.client.ship.PilotView;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraftcombat.client.CombatClientState;
import com.spacecraftcombat.control.ShipPrefs;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.net.HudPayload;
import com.spacecraftcombat.sim.LeadSolver;
import com.spacecraftcombat.weapon.ArmState;
import com.spacecraftcombat.weapon.WeaponCore;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** Viseur et état de combat du poste (§ 9). Tout y est indicatif : le serveur ne lit jamais ce dessin. */
public final class CombatHud implements HudElement {
	public static final int CYAN = 0xFF36E7EC;
	/** Vert clair : l'axe d'une arme rencontre un vaisseau. */
	private static final int HIT = 0xFF6BFF8E;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int PALE = 0xFFE6F2F4;
	private static final int SHADE = 0x9A15181B;
	private static final int BAD = 0xFFFF8A70;
	/** Ambre et rose imposés pour G1 et G2 ; les formes suffisent à les distinguer sans la couleur. */
	public static final int[] COLORS = {0xFFFFD166, 0xFFFF79C6, 0xFF8CE99A, 0xFFB9A1FF, 0xFFFF9F5A, 0xFF7FB8FF};
	private static final int EDGE = 14;
	private static final double FAR = 4096;
	/** Repères à moins de tant de pixels : réunis. */
	private static final int MERGE = 5;

	/** Dernière image, pour les essais client. */
	public static int markersDrawn;
	public static int axesDrawn;
	public static boolean bracketsDrawn;

	private final List<int[]> labels = new ArrayList<>();

	private record Spot(double x, double y, boolean visible, boolean behind) {
	}

	/** Solution d'un repère d'avance. {@code seconds} vaut NaN sans solution. */
	private record Lead(HudPayload.Marker marker, WeaponDef def, double seconds, @Nullable Vec3 direction, String state) {
		boolean valid() {
			return direction != null;
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		markersDrawn = 0;
		axesDrawn = 0;
		bracketsDrawn = false;
		labels.clear();
		Minecraft minecraft = Minecraft.getInstance();
		HudPayload hud = CombatClientState.hud();
		if (!CombatClientState.seated() || minecraft.level == null || minecraft.player == null || minecraft.gui.hud.isHidden()) {
			return;
		}
		float partial = delta.getGameTimeDeltaPartialTick(false);
		Font font = minecraft.font;
		Vec3 center = hud.target() == null ? null : center(minecraft, hud.target(), partial);
		List<Lead> leads = new ArrayList<>();
		if (center != null) {
			brackets(graphics, font, minecraft, hud.target(), center, partial);
			for (HudPayload.Marker marker : hud.markers()) {
				leads.add(solve(minecraft, marker, hud.target(), center, partial));
			}
		}
		if ((hud.groups().flags() & ShipPrefs.AXES) != 0) {
			axes(graphics, font, minecraft, hud, partial);
		}
		if (center != null && (hud.groups().flags() & ShipPrefs.MARKERS) != 0) {
			markers(graphics, font, minecraft, leads, center);
		}
		located(graphics, font, minecraft, partial);
		// En dernier : la croix reste visible quand un repère la recouvre.
		cross(graphics, minecraft, partial);
		panel(graphics, font, hud, leads);
	}

	// --- Projection -----------------------------------------------------------------------------------------------------------

	private static @Nullable ShipTransform pose(Minecraft minecraft, int shipId, float partial) {
		ShipEntity ship = shipId < 0 ? null : ShipManager.get(minecraft.level).byId(shipId);
		return ship == null ? null : ship.getClientExtension() instanceof ClientShipState client ? client.renderTransform(partial) : ship.getTransform();
	}

	private static Spot project(GuiGraphicsExtractor graphics, Minecraft minecraft, Vec3 at) {
		Camera camera = minecraft.gameRenderer.mainCamera();
		Vec3 offset = at.subtract(camera.position());
		Vector3fc forward = camera.forwardVector();
		boolean behind = offset.x * forward.x() + offset.y * forward.y() + offset.z * forward.z() <= 0.05;
		Vec3 p = minecraft.gameRenderer.projectPointToScreen(at);
		double nx = behind ? -p.x : p.x;
		double ny = behind ? -p.y : p.y;
		return new Spot((nx + 1) / 2 * graphics.guiWidth(), (1 - ny) / 2 * graphics.guiHeight(), !behind && Math.abs(nx) <= 1 && Math.abs(ny) <= 1, behind);
	}

	private static Spot toward(GuiGraphicsExtractor graphics, Minecraft minecraft, Vec3 direction) {
		return project(graphics, minecraft, minecraft.gameRenderer.mainCamera().position().add(direction.scale(FAR)));
	}

	/** Centre de la cible à l'image : sa pose affichée quand son vaisseau est chargé, sinon la mesure. */
	private static Vec3 center(Minecraft minecraft, HudPayload.Target target, float partial) {
		ShipTransform pose = pose(minecraft, target.ship(), partial);
		ShipEntity ship = pose == null ? null : ShipManager.get(minecraft.level).byId(target.ship());
		BoundingBox box = ship == null ? null : ship.getStorage().bounds();
		return box == null ? target.center()
			: pose.toWorld(new Vec3((box.minX() + box.maxX() + 1) / 2.0, (box.minY() + box.maxY() + 1) / 2.0, (box.minZ() + box.maxZ() + 1) / 2.0));
	}

	// --- Calcul ---------------------------------------------------------------------------------------------------------------

	private static Lead solve(Minecraft minecraft, HudPayload.Marker marker, HudPayload.Target target, Vec3 center, float partial) {
		WeaponDef def = CombatClientState.def(marker.weapon());
		ShipTransform pose = pose(minecraft, marker.ship(), partial);
		if (pose == null) {
			return new Lead(marker, def, Double.NaN, null, "no_solution");
		}
		Vec3 r = center.subtract(pose.toWorld(marker.muzzle()));
		Vec3 u = target.velocity().subtract(marker.inherited());
		if (def.spec().holdTicks() > 0) {
			// Le départ n'a lieu qu'au bout du maintien restant : la cible aura bougé d'autant.
			r = r.add(u.scale(Math.max(0, marker.holdTicks()) / 20.0));
		}
		double seconds = def.hitscan() ? 0 : LeadSolver.time(r.x, r.y, r.z, u.x, u.y, u.z, def.speed());
		if (Double.isNaN(seconds)) {
			return new Lead(marker, def, seconds, null, "no_solution");
		}
		Vec3 aim = r.add(u.scale(seconds));
		if (aim.length() > def.range()) {
			return new Lead(marker, def, seconds, null, "out_of_range");
		}
		if (aim.lengthSqr() < 1e-6) {
			return new Lead(marker, def, Double.NaN, null, "no_solution");
		}
		String state = marker.obstructed() ? "obstructed" : switch (ArmState.of(marker.state())) {
			case HOLDING -> "hold";
			case CHARGING, SERIES -> "reload";
			case EMP, DISABLED, OFFLINE -> "out_of_service";
			case READY -> "ready";
			default -> null;
		};
		return new Lead(marker, def, seconds, aim.normalize(), state);
	}

	private static String seconds(double value) {
		return String.format(Locale.FRANCE, "%.2f s", value);
	}

	// --- Dessin ---------------------------------------------------------------------------------------------------------------

	/** Axe réel du poste : au centre en vue avant, à sa vraie place en vue libre. */
	private static void cross(GuiGraphicsExtractor graphics, Minecraft minecraft, float partial) {
		ShipEntity ship = PilotView.commandedShip();
		int x = graphics.guiWidth() / 2;
		int y = graphics.guiHeight() / 2;
		BlockPos seat = ship == null ? null : ship.seats().seatOf(minecraft.player.getId());
		ShipTransform pose = seat == null ? null : pose(minecraft, ship.getId(), partial);
		if (pose != null) {
			Vector3d forward = PilotView.seatFrame(ship, seat, pose, new Quaterniond()).transform(new Vector3d(0, 0, -1));
			Spot spot = toward(graphics, minecraft, new Vec3(forward.x, forward.y, forward.z));
			if (!spot.visible()) {
				return;
			}
			x = (int) Math.round(spot.x() - 0.5);
			y = (int) Math.round(spot.y() - 0.5);
		}
		graphics.fill(x - 5, y - 1, x + 6, y + 2, 0x70000000);
		graphics.fill(x - 1, y - 5, x + 2, y + 6, 0x70000000);
		graphics.fill(x - 4, y, x + 5, y + 1, WHITE);
		graphics.fill(x, y - 4, x + 1, y + 5, WHITE);
	}

	private void brackets(GuiGraphicsExtractor graphics, Font font, Minecraft minecraft, HudPayload.Target target, Vec3 center, float partial) {
		Spot middle = project(graphics, minecraft, center);
		if (!middle.visible()) {
			chevron(graphics, middle, CYAN);
			return;
		}
		double[] rect = {middle.x() - 6, middle.y() - 6, middle.x() + 6, middle.y() + 6};
		ShipTransform pose = pose(minecraft, target.ship(), partial);
		BoundingBox box = pose == null ? null : ShipManager.get(minecraft.level).byId(target.ship()).getStorage().bounds();
		if (box != null) {
			for (int i = 0; i < 8; i++) {
				Spot corner = project(graphics, minecraft, pose.toWorld(new Vec3((i & 1) == 0 ? box.minX() : box.maxX() + 1,
					(i & 2) == 0 ? box.minY() : box.maxY() + 1, (i & 4) == 0 ? box.minZ() : box.maxZ() + 1)));
				if (!corner.behind()) {
					rect[0] = Math.min(rect[0], corner.x() - 2);
					rect[1] = Math.min(rect[1], corner.y() - 2);
					rect[2] = Math.max(rect[2], corner.x() + 2);
					rect[3] = Math.max(rect[3], corner.y() + 2);
				}
			}
		}
		int x0 = (int) Math.max(4, rect[0]);
		int y0 = (int) Math.max(14, rect[1]);
		int x1 = (int) Math.min(graphics.guiWidth() - 5, rect[2]);
		int y1 = (int) Math.min(graphics.guiHeight() - 60, rect[3]);
		int arm = Math.clamp(Math.min(x1 - x0, y1 - y0) / 4, 3, 14);
		for (int side = 0; side < 4; side++) {
			int cx = (side & 1) == 0 ? x0 : x1;
			int cy = (side & 2) == 0 ? y0 : y1;
			graphics.fill((side & 1) == 0 ? cx : cx - arm, cy, (side & 1) == 0 ? cx + arm : cx + 1, cy + 1, CYAN);
			graphics.fill(cx, (side & 2) == 0 ? cy : cy - arm, cx + 1, (side & 2) == 0 ? cy + arm : cy + 1, CYAN);
		}
		bracketsDrawn = true;
		if (y1 - y0 < graphics.guiHeight() / 4) {
			// Une cible proche remplit l'écran : on ne réserve que les silhouettes qui laissent de la place autour.
			labels.add(new int[] {x0, y0, x1 + 1, y1 + 1});
		}
		int mid = (x0 + x1) / 2;
		centered(graphics, font, Component.literal(Math.round(target.distance()) + " m"), mid, y1 + 4, CYAN);
		motion(graphics, font, minecraft, target, center, mid, y0 - 12);
		if (target.shield() >= 0) {
			shield(graphics, font, target.shield(), mid, y1 + 15);
		}
	}

	private void motion(GuiGraphicsExtractor graphics, Font font, Minecraft minecraft, HudPayload.Target target, Vec3 center, int x, int y) {
		Vec3 v = target.velocity();
		double speed = v.length();
		String text = Math.round(speed) + " m/s";
		if (Math.round(speed) == 0) {
			centered(graphics, font, Component.literal(text), x, y, PALE);
			return;
		}
		Camera camera = minecraft.gameRenderer.mainCamera();
		Vec3 sight = center.subtract(camera.position()).normalize();
		Vec3 across = v.subtract(sight.scale(v.dot(sight)));
		if (across.length() < 0.1 * speed) {
			centered(graphics, font, Component.literal(text + " ").append(Component.translatable("hud.spacecraft_combat." + (v.dot(sight) < 0 ? "closing" : "leaving"))),
				x, y, PALE);
			return;
		}
		Vector3fc left = camera.leftVector();
		Vector3fc up = camera.upVector();
		double sx = -(across.x * left.x() + across.y * left.y() + across.z * left.z());
		double sy = across.x * up.x() + across.y * up.y() + across.z * up.z();
		int sector = Math.floorMod((int) Math.round(Math.atan2(sy, sx) / (Math.PI / 4)), 8);
		int width = font.width(text) + 14;
		int left0 = x - width / 2;
		labels.add(new int[] {left0 - 2, y - 1, left0 + width + 2, y + 9});
		graphics.fill(left0 - 2, y - 1, left0 + width + 2, y + 9, SHADE);
		arrow(graphics, left0 + 5, y + 4, sector);
		graphics.text(font, text, left0 + 14, y, PALE, false);
	}

	/** Flèche dessinée, huit directions, 0 vers la droite puis sens antihoraire. */
	private static void arrow(GuiGraphicsExtractor graphics, int x, int y, int sector) {
		double angle = sector * Math.PI / 4;
		double dx = Math.cos(angle);
		double dy = -Math.sin(angle);
		line(graphics, x - 4 * dx, y - 4 * dy, x + 4 * dx, y + 4 * dy, CYAN, 0);
		for (int side = -1; side <= 1; side += 2) {
			double a = angle + side * 2.4;
			line(graphics, x + 4 * dx, y + 4 * dy, x + 4 * dx + 3.5 * Math.cos(a), y + 4 * dy - 3.5 * Math.sin(a), CYAN, 0);
		}
	}

	private void shield(GuiGraphicsExtractor graphics, Font font, int code, int x, int y) {
		Component text = code == 0 ? Component.translatable("hud.spacecraft_combat.shield.down") : code == 1 ? Component.translatable("hud.spacecraft_combat.shield.up")
			: Component.literal("≈ " + (code - 2) * 10 + " %");
		int gauge = code >= 2 ? 44 : 0;
		int width = 10 + gauge + font.width(text);
		int left = x - width / 2;
		labels.add(new int[] {left - 2, y - 1, left + width + 2, y + 9});
		graphics.fill(left - 2, y - 1, left + width + 2, y + 9, SHADE);
		int color = code == 0 ? BAD : CYAN;
		// Petit écu.
		graphics.fill(left, y, left + 7, y + 4, color);
		graphics.fill(left + 1, y + 4, left + 6, y + 6, color);
		graphics.fill(left + 2, y + 6, left + 5, y + 7, color);
		graphics.fill(left + 3, y + 7, left + 4, y + 8, color);
		for (int i = 0; i < 10 && gauge > 0; i++) {
			graphics.fill(left + 10 + i * 4, y + 1, left + 13 + i * 4, y + 7, i < code - 2 ? CYAN : 0x5036E7EC);
		}
		graphics.text(font, text, left + 10 + gauge, y, code == 0 ? BAD : PALE, false);
	}

	private void markers(GuiGraphicsExtractor graphics, Font font, Minecraft minecraft, List<Lead> leads, Vec3 center) {
		Spot target = project(graphics, minecraft, center);
		List<Spot> places = new ArrayList<>();
		List<List<Lead>> merged = new ArrayList<>();
		// Le premier repère est celui du groupe suivi : il garde sa place, les autres le rejoignent.
		for (Lead lead : leads) {
			if (!lead.valid()) {
				continue;
			}
			Spot spot = toward(graphics, minecraft, lead.direction());
			int same = -1;
			for (int i = 0; i < places.size() && same < 0; i++) {
				if (spot.visible() && places.get(i).visible() && Math.hypot(places.get(i).x() - spot.x(), places.get(i).y() - spot.y()) < MERGE) {
					same = i;
				}
			}
			if (same < 0) {
				places.add(spot);
				merged.add(new ArrayList<>(List.of(lead)));
			} else {
				merged.get(same).add(lead);
			}
		}
		for (int i = 0; i < places.size(); i++) {
			Spot spot = places.get(i);
			Lead first = merged.get(i).getFirst();
			int color = COLORS[first.marker().group()];
			if (!spot.visible()) {
				chevron(graphics, spot, color);
				continue;
			}
			markersDrawn++;
			if (target.visible()) {
				line(graphics, target.x(), target.y(), spot.x(), spot.y(), color & 0xFFFFFF | 0xB0000000, 3);
			}
			int x = (int) Math.round(spot.x());
			int y = (int) Math.round(spot.y());
			int row = y + 8;
			for (Lead lead : merged.get(i)) {
				int own = COLORS[lead.marker().group()];
				shape(graphics, x, y, 5, lead.marker().group(), own);
				Component name = Component.literal("G" + (lead.marker().group() + 1) + " · ").append(CombatClientState.shortName(lead.marker().weapon()));
				Component time = lead.def().hitscan() ? Component.translatable("hud.spacecraft_combat.instant") : Component.literal(seconds(lead.seconds()));
				if (lead.def().spec().holdTicks() > 0) {
					time = Component.translatable("hud.spacecraft_combat.hold", seconds(Math.max(0, lead.marker().holdTicks()) / 20.0), time);
				}
				Component state = lead.state() == null ? Component.translatable(ArmState.of(lead.marker().state()).key())
					: Component.translatable("hud.spacecraft_combat.state." + lead.state());
				row = label(graphics, font, x, row, own, name, time, "ready".equals(lead.state()) ? null : state);
			}
			if (first.def().coneHalfAngleDeg() > 0) {
				cone(graphics, minecraft, first.direction(), first.def().coneHalfAngleDeg(), color);
			}
		}
	}

	/** Étiquette de deux ou trois lignes, décalée vers le bas tant qu'elle en recouvre une autre. Rend la ligne suivante. */
	private int label(GuiGraphicsExtractor graphics, Font font, int x, int y, int color, Component name, Component time, @Nullable Component state) {
		int start = y;
		int width = Math.max(font.width(name), Math.max(font.width(time), state == null ? 0 : font.width(state)));
		int height = state == null ? 20 : 30;
		int left = Math.clamp(x - width / 2, 4, Math.max(4, graphics.guiWidth() - width - 4));
		y = free(left - 2, left + width + 2, y, height, 1);
		if (y + height > graphics.guiHeight() - 62) {
			// Plus de place avant la barre d'objets : l'étiquette passe au-dessus.
			y = Math.max(2, free(left - 2, left + width + 2, start - 16 - height, height, -1));
		}
		labels.add(new int[] {left - 2, y - 1, left + width + 2, y + height});
		graphics.fill(left - 2, y - 1, left + width + 2, y + height - 1, SHADE);
		graphics.text(font, name, left + (width - font.width(name)) / 2, y, color, false);
		graphics.text(font, time, left + (width - font.width(time)) / 2, y + 10, PALE, false);
		if (state != null) {
			graphics.text(font, state, left + (width - font.width(state)) / 2, y + 20, HudPalette.LABEL, false);
		}
		return y + height + 1;
	}

	/** Première hauteur libre dans ce sens pour une étiquette de cette largeur. */
	private int free(int x0, int x1, int y, int height, int way) {
		boolean moved = true;
		while (moved) {
			moved = false;
			for (int[] other : labels) {
				if (x0 < other[2] && x1 > other[0] && y - 1 < other[3] && y + height > other[1]) {
					y = way > 0 ? other[3] + 2 : other[1] - height - 1;
					moved = true;
				}
			}
		}
		return y;
	}

	private void axes(GuiGraphicsExtractor graphics, Font font, Minecraft minecraft, HudPayload hud, float partial) {
		int shown = hud.groups().active() | 1 << hud.groups().tracked();
		double distance = hud.target() == null ? CombatClientState.axisDistance() : hud.target().distance();
		ShipEntity own = PilotView.commandedShip();
		BlockPos seat = own == null ? null : own.seats().seatOf(minecraft.player.getId());
		ShipTransform station = seat == null ? null : pose(minecraft, own.getId(), partial);
		if (station == null) {
			return;
		}
		Vector3d f = PilotView.seatFrame(own, seat, station, new Quaterniond()).transform(new Vector3d(0, 0, -1));
		Vec3 forward = new Vec3(f.x, f.y, f.z);
		Vec3 eye = station.toWorld(Vec3.atCenterOf(seat));
		record Passage(int x, int y, int group, int weapon, int color, String note, double seconds, int[] count) {
		}
		List<Passage> passages = new ArrayList<>();
		int incompatible = 0;
		for (HudPayload.Arm arm : hud.arms()) {
			int groups = arm.groups() & shown;
			ShipTransform pose = groups == 0 ? null : pose(minecraft, arm.ship(), partial);
			if (pose == null) {
				continue;
			}
			int group = (groups & 1 << hud.groups().tracked()) != 0 ? hud.groups().tracked() : Integer.numberOfTrailingZeros(groups);
			WeaponDef def = CombatClientState.def(arm.weapon());
			Vec3 muzzle = pose.toWorld(arm.muzzle());
			Vec3 axis = pose.toWorldDir(arm.axis()).normalize();
			double u = axis.dot(forward);
			double flight = (distance - muzzle.subtract(eye).dot(forward)) / u;
			if (u <= 1e-3 || flight <= 0 && !arm.hit()) {
				// Canon de côté ou plan derrière la bouche : aucun passage à dessiner.
				incompatible++;
				continue;
			}
			String note = null;
			double stop = flight;
			if (arm.hit()) {
				// L'axe rencontre un vaisseau à portée : c'est le résultat cherché, pas un obstacle.
				stop = arm.obstacle();
				note = ArmState.of(arm.state()).bad() ? "blocked" : "hit";
			} else if (arm.obstacle() >= 0 && arm.obstacle() < flight) {
				stop = arm.obstacle();
				note = "obstructed";
			} else if (arm.obstacle() <= -2 && -2 - arm.obstacle() < flight) {
				stop = -2 - arm.obstacle();
				note = "unknown";
			} else if (flight > def.range()) {
				stop = def.range();
				note = "out_of_range";
			} else if (ArmState.of(arm.state()).bad()) {
				note = "blocked";
			} else if (ArmState.of(arm.state()) != ArmState.READY) {
				note = "reload";
			}
			int color = COLORS[group];
			Vec3 end = muzzle.add(axis.scale(stop));
			Spot from = project(graphics, minecraft, muzzle.add(axis.scale(Math.min(stop, 2))));
			Spot to = project(graphics, minecraft, end);
			if (!from.behind() && to.visible()) {
				line(graphics, Math.clamp(from.x(), -20, graphics.guiWidth() + 20), Math.clamp(from.y(), -20, graphics.guiHeight() + 20), to.x(), to.y(),
					color & 0xFFFFFF | 0x70000000, "obstructed".equals(note) || "unknown".equals(note) ? 2 : 0);
			}
			if (!to.visible()) {
				continue;
			}
			axesDrawn++;
			int x = (int) Math.round(to.x());
			int y = (int) Math.round(to.y());
			String found = note;
			Passage near = passages.stream().filter(p -> p.group() == group && p.weapon() == arm.weapon() && java.util.Objects.equals(p.note(), found)
				&& Math.hypot(p.x() - x, p.y() - y) < MERGE * 2).findFirst().orElse(null);
			if (near != null) {
				near.count()[0]++;
				continue;
			}
			passages.add(new Passage(x, y, group, arm.weapon(), color, note, def.hitscan() ? 0 : stop / def.speed(), new int[] {1}));
			if (def.coneHalfAngleDeg() > 0) {
				cone(graphics, minecraft, axis, def.coneHalfAngleDeg(), color);
			}
		}
		for (Passage p : passages) {
			// Point de passage plein : distinct du contour vide des repères d'avance.
			graphics.fill(p.x() - 1, p.y() - 1, p.x() + 2, p.y() + 2, p.color());
			Component text = Component.literal("G" + (p.group() + 1) + (p.count()[0] > 1 ? " ×" + p.count()[0] : "") + " ");
			text = text.copy().append(p.note() != null ? Component.translatable("hud.spacecraft_combat.state." + p.note())
				: CombatClientState.def(p.weapon()).hitscan() ? Component.translatable("hud.spacecraft_combat.instant") : Component.literal(seconds(p.seconds())));
			int width = font.width(text);
			int left = p.x() - width / 2;
			int y = Math.max(2, free(left - 2, left + width + 2, p.y() - 11, 9, -1));
			labels.add(new int[] {left - 2, y - 1, left + width + 2, y + 9});
			graphics.fill(left - 2, y - 1, left + width + 2, y + 9, SHADE);
			graphics.text(font, text, left, y, "hit".equals(p.note()) ? HIT : p.color(), false);
		}
		Component plane = Component.translatable("hud.spacecraft_combat.axes", Math.round(distance));
		if (incompatible > 0) {
			plane = plane.copy().append(" · ").append(Component.translatable("hud.spacecraft_combat.incompatible", incompatible));
		}
		centered(graphics, font, plane, graphics.guiWidth() / 2, graphics.guiHeight() / 2 + 46, HudPalette.LABEL);
	}

	/** Cercle de l'ouverture autour d'une direction, avec le champ de vision réel. */
	private static void cone(GuiGraphicsExtractor graphics, Minecraft minecraft, Vec3 direction, double half, int color) {
		Vec3 side = direction.cross(Math.abs(direction.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(direction);
		Spot before = null;
		double radius = Math.tan(Math.toRadians(half));
		for (int i = 0; i <= 24; i++) {
			double a = i * Math.PI / 12;
			Spot spot = toward(graphics, minecraft, direction.add(side.scale(Math.cos(a) * radius)).add(up.scale(Math.sin(a) * radius)).normalize());
			if (before != null && before.visible() && spot.visible() && i % 2 == 0) {
				line(graphics, before.x(), before.y(), spot.x(), spot.y(), color & 0xFFFFFF | 0xA0000000, 0);
			}
			before = spot;
		}
	}

	/** Module choisi dans la vue d'avaries. */
	private void located(GuiGraphicsExtractor graphics, Font font, Minecraft minecraft, float partial) {
		BlockPos pos = CombatClientState.located();
		ShipEntity ship = pos == null ? null : PilotView.commandedShip();
		ShipTransform pose = ship == null ? null : pose(minecraft, ship.getId(), partial);
		if (pose == null) {
			return;
		}
		Spot spot = project(graphics, minecraft, pose.toWorld(Vec3.atCenterOf(pos)));
		if (!spot.visible()) {
			chevron(graphics, spot, BAD);
			return;
		}
		int x = (int) spot.x();
		int y = (int) spot.y();
		graphics.outline(x - 5, y - 5, 11, 11, BAD);
		centered(graphics, font, Component.translatable("hud.spacecraft_combat.repair"), x, y + 8, BAD);
	}

	private static void chevron(GuiGraphicsExtractor graphics, Spot spot, int color) {
		double cx = graphics.guiWidth() / 2.0;
		double cy = graphics.guiHeight() / 2.0;
		double dx = spot.x() - cx;
		double dy = spot.y() - cy;
		double length = Math.hypot(dx, dy);
		if (length < 1e-6) {
			dy = length = 1;
		}
		double scale = Math.min((cx - EDGE) / Math.max(1e-6, Math.abs(dx)), (cy - EDGE) / Math.max(1e-6, Math.abs(dy)));
		double x = cx + dx * scale;
		double y = cy + dy * scale;
		double angle = Math.atan2(dy, dx);
		for (int side = -1; side <= 1; side += 2) {
			for (int t = 0; t < 2; t++) {
				double ox = x - t * Math.cos(angle);
				double oy = y - t * Math.sin(angle);
				line(graphics, ox, oy, ox + 8 * Math.cos(angle + side * 2.4), oy + 8 * Math.sin(angle + side * 2.4), color, 0);
			}
		}
	}

	/** Contour vide propre à chaque groupe : losange, carré, triangle, cercle, hexagone, croix. */
	public static void shape(GuiGraphicsExtractor graphics, int x, int y, int r, int group, int color) {
		if (group == 1) {
			graphics.outline(x - r + 1, y - r + 1, 2 * r - 1, 2 * r - 1, color);
			return;
		}
		if (group == 5) {
			line(graphics, x - r, y - r, x + r, y + r, color, 0);
			line(graphics, x - r, y + r, x + r, y - r, color, 0);
			return;
		}
		int sides = group == 0 ? 4 : group == 2 ? 3 : group == 3 ? 12 : 6;
		double start = group == 4 ? 0 : -Math.PI / 2;
		for (int i = 0; i < sides; i++) {
			double a = start + 2 * Math.PI * i / sides;
			double b = start + 2 * Math.PI * (i + 1) / sides;
			line(graphics, x + r * Math.cos(a), y + r * Math.sin(a), x + r * Math.cos(b), y + r * Math.sin(b), color, 0);
		}
	}

	/** Trait d'un pixel ; {@code dash} pixels pleins puis autant de vides, 0 pour un trait continu. */
	private static void line(GuiGraphicsExtractor graphics, double x0, double y0, double x1, double y1, int color, int dash) {
		int steps = (int) Math.min(2000, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
		int run = Integer.MIN_VALUE;
		int runEnd = 0;
		int row = 0;
		for (int i = 0; i <= steps; i++) {
			if (dash > 0 && i / dash % 2 == 1) {
				continue;
			}
			int x = (int) Math.round(x0 + (x1 - x0) * i / Math.max(1, steps));
			int y = (int) Math.round(y0 + (y1 - y0) * i / Math.max(1, steps));
			// Pixels voisins d'une même ligne : un seul rectangle.
			if (run != Integer.MIN_VALUE && y == row && x == runEnd) {
				runEnd++;
				continue;
			}
			if (run != Integer.MIN_VALUE) {
				graphics.fill(run, row, runEnd, row + 1, color);
			}
			run = x;
			runEnd = x + 1;
			row = y;
		}
		if (run != Integer.MIN_VALUE) {
			graphics.fill(run, row, runEnd, row + 1, color);
		}
	}

	private void centered(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color) {
		int width = font.width(text);
		int left = x - width / 2;
		labels.add(new int[] {left - 2, y - 1, left + width + 2, y + 9});
		graphics.fill(left - 2, y - 1, left + width + 2, y + 9, SHADE);
		graphics.text(font, text, left, y, color, false);
	}

	// --- Panneau --------------------------------------------------------------------------------------------------------------

	private record Row(int shape, Component name, Component value, int color, double bar) {
	}

	private static void panel(GuiGraphicsExtractor graphics, Font font, HudPayload hud, List<Lead> leads) {
		List<Row> rows = new ArrayList<>();
		for (int group : hud.groups().order()) {
			if (group < 0 || group >= WeaponCore.GROUPS) {
				continue;
			}
			List<HudPayload.Arm> arms = hud.arms().stream().filter(arm -> (arm.groups() & 1 << group) != 0).toList();
			if (!arms.isEmpty()) {
				rows.add(group(hud, group, arms, leads));
			}
		}
		HudPayload.Defense defense = hud.defense();
		if (defense.turrets() > 0) {
			rows.add(new Row(-1, Component.translatable("hud.spacecraft_combat.anti_emp"), Component.translatable("hud.spacecraft_combat.anti_emp.value",
				defense.ready(), defense.turrets(), defense.rounds()), defense.ready() == 0 ? BAD : PALE, -1));
		}
		if (defense.empModules() > 0) {
			rows.add(new Row(-1, Component.translatable("hud.spacecraft_combat.emp_down", defense.empModules()), Component.literal(seconds(defense.empTicks() / 20.0)),
				BAD, -1));
		}
		if (hud.shield().pause() > 0 && hud.shield().capacity() > 0) {
			rows.add(new Row(-1, Component.translatable(hud.shield().up() ? "hud.spacecraft_combat.shield.pause" : "hud.spacecraft_combat.shield.broken"),
				Component.literal(seconds(hud.shield().pause() / 20.0)), hud.shield().up() ? PALE : BAD, -1));
		}
		HudPayload.Power power = hud.power();
		if (power.suspended()) {
			rows.add(new Row(-1, Component.translatable("hud.spacecraft_combat.reserve_hold"), Component.literal(power.reserve() + " %"), BAD, -1));
		}
		if (rows.isEmpty()) {
			return;
		}
		int width = HudPalette.WIDTH + 10;
		int height = HudPalette.panelHeight(rows.size());
		int x = graphics.guiWidth() - width - HudPalette.MARGIN;
		int y = Math.max(HudPalette.MARGIN, graphics.guiHeight() / 2 - height / 2);
		graphics.fill(x, y, x + width, y + height, HudPalette.PANEL);
		graphics.outline(x, y, width, height, HudPalette.EDGE);
		Component title = Component.translatable("hud.spacecraft_combat.title");
		graphics.text(font, title, x + HudPalette.PADDING, y + 4, HudPalette.AMBER, false);
		if (power.profile() >= 0) {
			Component profile = profile(power.profile());
			graphics.text(font, profile, x + width - HudPalette.PADDING - font.width(profile), y + 4, HudPalette.LABEL, false);
		}
		int line = y + height - rows.size() * HudPalette.ROW - 3;
		for (Row row : rows) {
			int left = x + HudPalette.PADDING;
			if (row.shape() >= 0) {
				shape(graphics, left + 3, line + 3, 3, row.shape(), COLORS[row.shape()]);
				left += 11;
			}
			int valueWidth = font.width(row.value());
			String name = row.name().getString();
			int room = x + width - HudPalette.PADDING - valueWidth - 4 - left;
			graphics.text(font, font.width(name) <= room ? name : font.plainSubstrByWidth(name, Math.max(0, room - 4)) + "…", left, line, HudPalette.LABEL, false);
			graphics.text(font, row.value(), x + width - HudPalette.PADDING - valueWidth, line, row.color(), false);
			if (row.bar() >= 0) {
				graphics.fill(left, line + 8, left + (int) ((x + width - HudPalette.PADDING - left) * Math.min(1, row.bar())), line + 9, COLORS[row.shape()] & 0xFFFFFF | 0xA0000000);
			}
			line += HudPalette.ROW;
		}
	}

	public static Component profile(int index) {
		List<String> names = com.spacecraftcombat.data.CombatOptions.PROFILES;
		return Component.translatable("gui.spacecraft_combat.profile." + (index >= 0 && index < names.size() ? names.get(index) : "custom"));
	}

	private static Row group(HudPayload hud, int group, List<HudPayload.Arm> arms, List<Lead> leads) {
		boolean active = (hud.groups().active() & 1 << group) != 0;
		long ready = arms.stream().filter(arm -> ArmState.of(arm.state()) == ArmState.READY).count();
		HudPayload.Arm sample = arms.stream().filter(HudPayload.Arm::reference).findFirst().orElse(arms.getFirst());
		Component name = Component.literal((group == hud.groups().tracked() ? "» " : "") + "G" + (group + 1) + " ").append(CombatClientState.shortName(sample.weapon()))
			.append(arms.size() > 1 ? " ×" + arms.size() : "");
		double charge = arms.stream().mapToInt(HudPayload.Arm::charge).average().orElse(0) / 100;
		if (!active) {
			return new Row(group, name, Component.translatable("hud.spacecraft_combat.group_off"), HudPalette.LABEL, -1);
		}
		HudPayload.Arm holding = arms.stream().filter(arm -> ArmState.of(arm.state()) == ArmState.HOLDING).findFirst().orElse(null);
		if (holding != null) {
			return new Row(group, name, Component.translatable("hud.spacecraft_combat.holding", holding.hold()), PALE, holding.hold() / 100.0);
		}
		// Solution impossible du groupe : dite ici, faute de point à viser.
		String lead = leads.stream().filter(l -> l.marker().group() == group && !l.valid()).map(Lead::state).findFirst().orElse(null);
		if (ready > 0) {
			if (lead != null && leads.stream().noneMatch(l -> l.marker().group() == group && l.valid())) {
				return new Row(group, name, Component.translatable("hud.spacecraft_combat.state." + lead), BAD, charge);
			}
			int rounds = arms.stream().mapToInt(HudPayload.Arm::rounds).filter(r -> r >= 0).sum();
			boolean uses = arms.stream().anyMatch(arm -> arm.rounds() >= 0);
			Component value = Component.translatable("hud.spacecraft_combat.state.ready");
			return new Row(group, name, uses ? value.copy().append(" · " + rounds) : value, PALE, charge);
		}
		ArmState worst = ArmState.of(arms.stream().mapToInt(HudPayload.Arm::state).min().orElse(0));
		HudPayload.Arm waiting = arms.stream().filter(arm -> arm.waitTicks() > 0).min(java.util.Comparator.comparingInt(HudPayload.Arm::waitTicks)).orElse(null);
		if (worst == ArmState.SERIES && waiting != null) {
			return new Row(group, name, Component.literal(seconds(waiting.waitTicks() / 20.0)), HudPalette.LABEL, charge);
		}
		return new Row(group, name, Component.translatable(worst.key()), worst.bad() ? BAD : HudPalette.LABEL, charge);
	}
}

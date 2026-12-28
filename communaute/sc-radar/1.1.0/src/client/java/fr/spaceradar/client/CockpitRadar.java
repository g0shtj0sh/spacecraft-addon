package fr.spaceradar.client;

import com.spacecraft.client.hud.HudPalette;
import com.spacecraft.client.remote.ClientRemoteView;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.client.ship.PilotView;
import com.spacecraft.client.space.ClientEarth;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import fr.spaceradar.RadarPayloads;
import fr.spaceradar.client.Contacts.Heard;
import fr.spaceradar.client.Scope.Blip;
import fr.spaceradar.client.Scope.Picture;
import fr.spaceradar.mixin.client.EarthHudInvoker;
import java.util.List;
import java.util.OptionalInt;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/** Le petit radar en bas à droite, transparent pour gêner la vue le moins possible. On ne le voit qu'assis dans un cockpit, quand un radar tourne à bord. */
final class CockpitRadar implements HudElement {
	private static final Scope SCOPE = Scope.COCKPIT;
	private static final int WIDTH = 98, HEIGHT = 88 + 12, GAP = 4, LABEL = 0xFFF2F6F9;

	private static final int[] STEP_X = {-1, 1, 0, 0}, STEP_Y = {0, 0, -1, 1};

	/** Le dernier tour d'un radar et sa place à bord. */
	private record Aboard(Heard heard, BlockPos pos) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		ShipEntity ship = PilotView.pilotedShip();
		if (ship == null || minecraft.player == null || minecraft.level == null || minecraft.gui.hud.isHidden() || ClientRemoteView.hasSession()) {
			return;
		}
		BlockPos seat = ship.seats().seatOf(minecraft.player.getId());
		Aboard radar = seat == null || !ship.seats().isCockpit(seat) ? null : best(ship);
		if (radar == null) {
			return;
		}
		float partial = delta.getGameTimeDeltaPartialTick(false);
		double now = minecraft.level.getGameTime() + partial;
		ShipTransform pose = ship.getClientExtension() instanceof ClientShipState state ? state.currentTransform() : ship.getTransform();
		// Le rond est couché dans le plan du vaisseau : le haut du rond est devant le pilote, quel que soit le sens du vaisseau.
		// Le siège, et pas le regard : un passager qui tourne la tête ne fait pas tourner le rond.
		Quaterniond view = PilotView.seatFrame(ship, seat, pose, new Quaterniond());
		Picture picture = SCOPE.picture(minecraft.level, RadarPayloads.key(ship.getUUID(), radar.pos), radar.heard, pose.toWorld(Vec3.atLowerCornerOf(radar.pos).add(1, 2, 1)), axis(view, 0, 0, -1), axis(view, 1, 0, 0),
			axis(view, 0, 1, 0), now);
		int x = g.guiWidth() - HudPalette.MARGIN - WIDTH, y = g.guiHeight() - HudPalette.MARGIN - HEIGHT;
		OptionalInt slice = ClientEarth.slice(minecraft.level);
		if (slice.isPresent()) { // collé au-dessus du panneau « Navigation », qui a une ligne ou trois
			int lines = EarthHudInvoker.spaceradar$lines(slice.getAsInt(), ClientRemoteView.viewPoint(minecraft.player.position()), ClientEarth.layout()).size();
			y -= HudPalette.panelHeight(lines) + GAP - HudPalette.MARGIN / 2;
		}
		draw(g, minecraft.font, x, y, radar.heard.sweep().range(), picture);
	}

	static Vec3 axis(Quaterniond view, double x, double y, double z) {
		Vector3d way = view.transform(new Vector3d(x, y, z));
		return new Vec3(way.x, way.y, way.z);
	}

	/** Celui qui porte le plus loin, s'il y en a plusieurs. */
	private static @Nullable Aboard best(ShipEntity ship) {
		Aboard best = null;
		for (BlockPos pos : ShipRadars.of(ship)) {
			Heard heard = Contacts.of(RadarPayloads.key(ship.getUUID(), pos));
			if (heard != null && heard.sweep().cockpit() && (best == null || heard.sweep().range() > best.heard.sweep().range())) {
				best = new Aboard(heard, pos);
			}
		}
		return best;
	}

	private static void draw(GuiGraphicsExtractor g, Font font, int x, int y, int range, Picture picture) {
		List<Blip> blips = picture.blips();
		int sx = x + (WIDTH - SCOPE.size()) / 2;
		SCOPE.background(g, sx, y, 0xFFFFFFFF);
		SCOPE.sweep(g, sx, y, picture, range, -1);
		// La portée, dans le coin que le rond laisse libre.
		Component far = Contacts.distance(range);
		text(g, font, far, x + WIDTH - font.width(far) - 1, y, LABEL);
		// En dessous : à quelle distance est la grille la plus proche.
		int ty = y + HEIGHT - 9;
		Blip near = null;
		for (Blip blip : blips) {
			near = near == null || blip.distance() < near.distance() ? blip : near;
		}
		if (near == null) {
			text(g, font, Component.translatable("hud.spaceradar.none"), x + 5, ty, LABEL);
			return;
		}
		int color = Contacts.color(near.contact());
		for (int way = 0; way < 4; way++) {
			Scope.mark(g, x + 8 + STEP_X[way], ty + 4 + STEP_Y[way], near.contact(), Scope.OUTLINE, 2);
		}
		Scope.mark(g, x + 8, ty + 4, near.contact(), color, 2);
		text(g, font, Contacts.distance(near.distance()), x + 15, ty, color);
		Component count = Component.literal(String.valueOf(blips.size()));
		text(g, font, count, x + WIDTH - 4 - font.width(count), ty, LABEL);
	}

	/** Un texte bordé de sombre tout autour : sans fond derrière, il doit se lire aussi sur un ciel clair. */
	private static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		for (int way = 0; way < 4; way++) {
			g.text(font, text, x + STEP_X[way], y + STEP_Y[way], Scope.OUTLINE, false);
		}
		g.text(font, text, x, y, color, false);
	}
}
